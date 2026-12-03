package com.antai.xiaozhi.service;

import com.antai.xiaozhi.ai.DeepSeekClient;
import com.antai.xiaozhi.common.BizException;
import com.antai.xiaozhi.common.ErrorCode;
import com.antai.xiaozhi.common.Texts;
import com.antai.xiaozhi.config.AppProperties;
import com.antai.xiaozhi.controller.dto.AgentReply;
import com.antai.xiaozhi.controller.dto.IntakeResult;
import com.antai.xiaozhi.controller.dto.ListingVO;
import com.antai.xiaozhi.repository.ListingRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 小智：一句话 → 选工具 → 执行 → 一句话回复。
 *
 * 上游：AgentController.chat；
 * 下游：DeepSeekClient.chatRaw 选工具 → repository.findPage 查房源 / IntakeService.intakeFromText 建草稿。
 *
 * 两个工具：search_listings 查房源、start_intake 整理房源草稿。
 * 多轮靠客户端带历史（server 不存会话状态），最多保留最近 8 条，且每条都截断。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentService {

    private static final int MAX_HISTORY = 8;
    private static final int MAX_TEXT = 1000;
    private static final int MAX_HISTORY_ITEM = 1000;

    private static final String SYSTEM = """
            你是房产门店的助手小智。用户用一句话说需求。
            规则：
            1. 找房 → 调用 search_listings；录入房源 → 调用 start_intake，把用户描述原样传进 text；
            2. 参数只填用户明确说到的，没说就不要猜；结合上下文理解（例如用户说「那 200 万的呢」，沿用上一轮的区域和户型）；
            3. 最后用一句话回复（不超过 40 字）；
            4. 没找到就直说，并提示可以放宽哪个条件。
            """;

    private static final String TOOLS = """
            [{"type":"function","function":{
              "name":"search_listings",
              "description":"按条件检索门店房源库",
              "parameters":{"type":"object","properties":{
                "keyword":{"type":"string","description":"小区名、房号或房源编号等关键词"},
                "district":{"type":"string","description":"区，如 红桥区"},
                "rooms":{"type":"integer","description":"几室"},
                "maxPrice":{"type":"number","description":"最高总价，单位万元"},
                "minPrice":{"type":"number","description":"最低总价，单位万元"},
                "minArea":{"type":"number","description":"最小面积，平方米"}
              },"required":[]}}},
             {"type":"function","function":{
              "name":"start_intake",
              "description":"用户要录入/登记一套新房源时调用，把房源描述原文传入",
              "parameters":{"type":"object","properties":{
                "text":{"type":"string","description":"用户对这套房源的完整描述"}
              },"required":["text"]}}}]
            """;

    private final DeepSeekClient client;
    private final ListingRepository repository;
    private final IntakeService intakeService;
    private final AppProperties props;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 小智对话入口：带工具调用的单轮循环。
     * 模型要么回自然语言，要么要调 search_listings / start_intake；工具结果再拼回下一轮。
     */
    public AgentReply chat(String text, List<Map<String, String>> history) {
        // 用户输入直接进模型上下文，必须限长，避免一次请求烧掉大量 token。
        text = Texts.require(text, MAX_TEXT, "内容");
        ObjectNode body = objectMapper.createObjectNode();
        body.put("model", props.getAi().getModel());
        body.put("temperature", 0);
        body.put("max_tokens", 400);
        ArrayNode messages = body.putArray("messages");
        messages.addObject().put("role", "system").put("content", SYSTEM);

        if (history != null) {
            int from = Math.max(0, history.size() - MAX_HISTORY);
            for (int i = from; i < history.size(); i++) {
                Map<String, String> h = history.get(i);
                String role = h.get("role");
                String content = h.get("content");
                if (role == null || content == null || content.isBlank()) continue;
                if (!role.equals("user") && !role.equals("assistant")) continue;
                // 历史也逐条截断：客户端可能回传一整段长文本。
                messages.addObject().put("role", role).put("content", Texts.cap(content, MAX_HISTORY_ITEM));
            }
        }
        messages.addObject().put("role", "user").put("content", text);

        try {
            body.set("tools", objectMapper.readTree(TOOLS));
        } catch (Exception e) {
            throw new BizException(ErrorCode.AI_FAILED, "工具定义错误");
        }

        JsonNode msg = client.chatRaw(body);
        JsonNode toolCalls = msg.path("tool_calls");

        if (toolCalls.isMissingNode() || !toolCalls.isArray() || toolCalls.isEmpty()) {
            String reply = msg.path("content").asText("");
            return new AgentReply(reply.isBlank() ? "没太听懂，换个说法试试" : reply,
                    List.of(), "none", null);
        }

        JsonNode call = toolCalls.get(0);
        String name = call.path("function").path("name").asText();
        JsonNode args = parseArgs(call.path("function").path("arguments").asText("{}"));
        log.info("agent tool={} args={}", name, args);

        if ("start_intake".equals(name)) {
            return doIntake(text, args);
        }
        List<ListingVO> hits = search(args);
        return new AgentReply(reply(args, hits), brief(hits), "search", null);
    }

    /** 执行 start_intake：用模型补全的文本走统一解析管线，并返回 taskId 给前端跳确认页。 */
    private AgentReply doIntake(String utterance, JsonNode args) {
        String desc = args.path("text").asText("");
        if (desc.isBlank()) desc = utterance;
        // reqId 用 UUID：同一毫秒内两次录入不会撞车，也避免和前端 reqId 冲突。
        IntakeResult r = intakeService.intakeFromText("z" + UUID.randomUUID().toString().replace("-", ""), desc, "agent");
        var d = r.draft();
        StringBuilder sb = new StringBuilder("已识别：");
        sb.append(d.communityName() == null ? "小区未识别" : d.communityName());
        if (d.rooms() != null) sb.append(" ").append(d.rooms()).append("室");
        if (d.area() != null) sb.append(" ").append(d.area()).append("平");
        if (d.salePrice() != null) sb.append(" ").append(d.salePrice()).append("万");
        sb.append("，去确认一下");
        return new AgentReply(sb.toString(), List.of(), "intake", r.taskId());
    }

    /** 把模型给的 arguments 解析成对象；不是对象就按坏参数处理，避免后续 path() 误读。 */
    private JsonNode parseArgs(String s) {
        try {
            JsonNode node = objectMapper.readTree(s);
            if (node == null || !node.isObject()) {
                throw new BizException(ErrorCode.AI_FAILED, "参数不是 JSON 对象");
            }
            return node;
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException(ErrorCode.AI_FAILED, "参数解析失败");
        }
    }

    /** 执行 search_listings：先 SQL 模糊查 50 条，再在 Java 里做结构化过滤，最后只留 6 条。 */
    private List<ListingVO> search(JsonNode args) {
        String keyword = args.path("keyword").asText("");
        List<ListingVO> all = repository.findPage(
                com.antai.xiaozhi.controller.dto.ListingQuery.of(keyword, "", 1, 50));
        String district = args.path("district").asText("");
        // 模型可能把可选参数显式传成 null，has() 会返回 true、asInt() 会变成 0；
        // 所以必须判断 isNumber()，否则“不限价格”会被当成“0 万以内”。
        Integer rooms = intArg(args, "rooms");
        BigDecimal maxPrice = decimalArg(args, "maxPrice");
        BigDecimal minPrice = decimalArg(args, "minPrice");
        BigDecimal minArea = decimalArg(args, "minArea");

        List<ListingVO> out = new ArrayList<>();
        for (ListingVO v : all) {
            if (!district.isEmpty() && (v.district() == null || !v.district().contains(district))) continue;
            if (rooms != null && (v.rooms() == null || !v.rooms().equals(rooms))) continue;
            if (maxPrice != null && (v.salePrice() == null || v.salePrice().compareTo(maxPrice) > 0)) continue;
            if (minPrice != null && (v.salePrice() == null || v.salePrice().compareTo(minPrice) < 0)) continue;
            if (minArea != null && (v.area() == null || v.area().compareTo(minArea) < 0)) continue;
            out.add(v);
            if (out.size() >= 6) break;
        }
        return out;
    }

    /** 用一句话复述检索条件；只复述真正生效的条件，避免把 null 说成 0。 */
    private String reply(JsonNode args, List<ListingVO> hits) {
        if (hits.isEmpty()) return "没找到符合条件的房源，试试放宽价格或楼层";
        StringBuilder sb = new StringBuilder("找到 " + hits.size() + " 套");
        String district = args.path("district").asText("");
        if (!district.isEmpty()) sb.append("，").append(district);
        Integer rooms = intArg(args, "rooms");
        BigDecimal maxPrice = decimalArg(args, "maxPrice");
        if (rooms != null) sb.append("，").append(rooms).append("室");
        if (maxPrice != null) {
            sb.append("，").append(maxPrice.stripTrailingZeros().toPlainString()).append("万以内");
        }
        return sb.append("。点我看列表").toString();
    }

    /** 读整数工具参数：缺失、null、非数字一律视为“没说”，不默认成 0。 */
    private Integer intArg(JsonNode args, String name) {
        JsonNode n = args.get(name);
        return n != null && n.isNumber() ? n.asInt() : null;
    }

    /** 读小数工具参数：同上，避免模型传 null 时把价格条件误设成 0。 */
    private BigDecimal decimalArg(JsonNode args, String name) {
        JsonNode n = args.get(name);
        return n != null && n.isNumber() ? n.decimalValue() : null;
    }

    /** 给前端的房源摘要：只放卡片需要的四个字段，价格按租/售区分单位。 */
    private List<AgentReply.Item> brief(List<ListingVO> hits) {
        List<AgentReply.Item> out = new ArrayList<>();
        for (ListingVO v : hits) {
            String price = v.dealType() != null && v.dealType().contains("租")
                    ? (v.rentPrice() == null ? "" : v.rentPrice() + " 元/月")
                    : (v.salePrice() == null ? "" : v.salePrice() + " 万");
            out.add(new AgentReply.Item(v.id(), v.communityName(),
                    (v.rooms() == null ? "" : v.rooms() + "室") + (v.area() == null ? "" : " · " + v.area() + "㎡"),
                    price));
        }
        return out;
    }
}