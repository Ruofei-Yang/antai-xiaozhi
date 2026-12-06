package com.antai.xiaozhi.ai;

import com.antai.xiaozhi.common.BizException;
import com.antai.xiaozhi.common.ErrorCode;
import com.antai.xiaozhi.controller.dto.ListingDraft;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 用大模型把一段房源文字/截图 JSON 抽成结构化字段。
 *
 * 上游：HybridExtractor（文本）、MediaIntakeService（截图）；
 * 下游：DeepSeekClient 发模型请求，结果封装成 Extraction 回到调用方。
 *
 * 三条原则：
 * 1. 提示词里给全字段名 + 单位约定，模型才知道「118」是万还是元；
 * 2. 缺失一律要求返回 null，禁止它合理推测；
 * 3. 返回值必须过业务校验（单价 = 售价×10000/面积），对不上就警告。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AiParser {

    private static final ObjectMapper OM = new ObjectMapper();
    private static final int MAX_INPUT_CHARS = 4000;
    private static final String FENCE = String.valueOf((char) 96).repeat(3);
    private static final java.util.regex.Pattern PHONE =
            java.util.regex.Pattern.compile("(1[3-9][0-9]{9})");

    private final DeepSeekClient client;

    public static final String SYSTEM_PROMPT = """
            你是房产中介门店的房源信息抽取助手。用户给你一段房源文字，你只输出一个 JSON 对象。

            字段与单位约定（拿不到就填 null，绝对不要推测）：
            crmNo            房源编号，形如 FY-19-1147
            dealType         出售 或 出租
            propertyType     住宅 / 别墅 / 公寓 / 商铺 / 写字楼
            communityName    小区名，只要小区名本身，不要带区、路、栋
            building         座栋，如 55号 / 3栋 / 11号楼
            unit             单元，如 2单元
            roomNo           房号，如 903
            floor            所在楼层，整数
            floorTotal       总层数，整数
            rooms            室，整数
            halls            厅，整数
            baths            卫，整数
            balconies        阳台，整数
            area             建筑面积，单位平方米，数字
            orientation      朝向，如 南北 / 南
            decoration       毛坯 / 简装 / 中装 / 精装 / 豪装
            propertyNature   商品房 / 房改房 / 经济适用房 等
            salePrice        售价，单位万元，数字
            rentPrice        租金，单位元每月，数字
            remark           其他有用信息（满五唯一、急售、看房时间等），一句话

            输出格式示例：
            {"crmNo":null,"dealType":"出售","propertyType":"住宅","communityName":"仁爱花园","building":"55号","unit":"2单元","roomNo":"903","floor":9,"floorTotal":10,"rooms":1,"halls":1,"baths":1,"balconies":1,"area":46.5,"orientation":"南北","decoration":"精装","propertyNature":"商品房","salePrice":118,"rentPrice":null,"remark":"满五唯一"}

            注意：
            - 原文没有的信息填 null，不要自己算、不要编；
            - 面积单位统一平方米，售价统一万元，租金统一元/月；
            - 只输出 JSON，不要解释。
            """;

    /** 文本抽取：超长只取前 4000 字，防止模型请求体无限增长。 */
    public Extraction extract(String text) {
        if (text == null || text.isBlank()) {
            throw new BizException(ErrorCode.BAD_PARAM, "没有可解析的文字");
        }

        //这一步才是给ai发送已经保证合规的文本，调用chat给他分析
        //文本还是传进来的文本，在这期间，它从text变为safetext变为text又变为input,因为方法层层调用。。

        String input = text.length() > MAX_INPUT_CHARS ? text.substring(0, MAX_INPUT_CHARS) : text;

        //chat方法里写了一堆调用失败的检验，别看了哈
        DeepSeekClient.Completion c = client.chat(SYSTEM_PROMPT, input);
        log.info("deepseek extract done: tokens={}+{}, {}ms",
                c.promptTokens(), c.completionTokens(), c.latencyMs());

        //parseJson也是方法，不过终于到了最后一步，准备给前端返回请求结果的信息了，回到service类看extract方法下一步
        return parseJson(c.content());
    }

    /** 视觉/语音链路拿到的也是同一份 JSON，映射逻辑复用这里。 */
    public Extraction parseJson(String content) {
        JsonNode node = readJson(content);
        ListingDraft draft = new ListingDraft(
                text(node, "crmNo"), or(text(node, "dealType"), "出售"),
                or(text(node, "propertyType"), "住宅"),
                null, null,
                text(node, "communityName"), text(node, "building"), text(node, "unit"),
                text(node, "roomNo"), integer(node, "floor"), integer(node, "floorTotal"),
                integer(node, "rooms"), integer(node, "halls"), integer(node, "baths"),
                integer(node, "balconies"), decimal(node, "area"), normOrient(text(node, "orientation")),
                normDecor(text(node, "decoration")), text(node, "propertyNature"),
                decimal(node, "salePrice"), decimal(node, "rentPrice"),
                maskPhones(text(node, "remark")));

        Map<String, Double> conf = new LinkedHashMap<>();
        List<String> matched = new ArrayList<>();
        mark(conf, matched, "小区", draft.communityName());
        mark(conf, matched, "座栋", draft.building());
        mark(conf, matched, "单元", draft.unit());
        mark(conf, matched, "房号", draft.roomNo());
        mark(conf, matched, "楼层", draft.floor());
        mark(conf, matched, "房型", draft.rooms());
        mark(conf, matched, "面积", draft.area());
        mark(conf, matched, "售价", draft.salePrice());
        mark(conf, matched, "租价", draft.rentPrice());
        mark(conf, matched, "朝向", draft.orientation());
        mark(conf, matched, "装修", draft.decoration());

        List<String> warnings = new ArrayList<>();
        if (draft.communityName() == null) {
            warnings.add("模型没抽到小区名，去重会失效，请手动补");
        }
        if (draft.area() == null && draft.rooms() == null) {
            warnings.add("面积和房型都没抽到，请核对原文");
        }
        if (draft.salePrice() != null && draft.area() != null
                && draft.area().compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal unit = draft.salePrice().multiply(new BigDecimal("10000"))
                    .divide(draft.area(), 0, java.math.RoundingMode.HALF_UP);
            if (unit.intValue() < 1000 || unit.intValue() > 200000) {
                warnings.add("算出的单价 " + unit + " 元/平米 偏离常识，售价或面积可能识别错");
            }
        }
        return new Extraction(draft, conf, warnings, matched, "deepseek");
    }

    /** 模型偶尔还是会给 markdown 围栏，这里剥一层 */
    private JsonNode readJson(String content) {
        if (content == null || content.isBlank()) {
            throw new BizException(ErrorCode.AI_FAILED, "模型没有返回内容");
        }
        String s = content.trim();
        if (s.startsWith(FENCE)) {
            int first = s.indexOf('{');
            int last = s.lastIndexOf('}');
            if (first >= 0 && last > first) s = s.substring(first, last + 1);
        }
        try {
            JsonNode node = OM.readTree(s);
            if (node == null || !node.isObject()) {
                throw new BizException(ErrorCode.AI_FAILED, "模型返回的不是 JSON 对象");
            }
            return node;
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException(ErrorCode.AI_FAILED, "模型返回的不是合法 JSON");
        }
    }

    /** 枚举值归一：模型可能给「精装修」，库里统一「精装」 */
    private String normDecor(String s) {
        if (s == null) return null;
        if (s.contains("精")) return "精装";
        if (s.contains("豪")) return "豪装";
        if (s.contains("中")) return "中装";
        if (s.contains("简")) return "简装";
        if (s.contains("毛坯")) return "毛坯";
        return s;
    }

    /** 朝向归一：去掉空格和「朝向」前缀，保留东南/南北这类值。 */
    private String normOrient(String s) {
        if (s == null) return null;
        return s.replace(" ", "").replace("朝向", "");
    }

    /** 联系方式一律打码，模型不负责合规，我们负责 */
    private String maskPhones(String s) {
        if (s == null) return null;
        return PHONE.matcher(s).replaceAll(m -> m.group(1).substring(0, 3) + "****"
                + m.group(1).substring(7));
    }

    /** 有值才记置信度和命中标签；模型给 null 的字段不参与打分。 */
    private void mark(Map<String, Double> conf, List<String> matched, String label, Object v) {
        if (v != null) {
            conf.put(label, 0.9);
            matched.add(label);
        }
    }

    /** 安全取字符串：null/字面量 "null"/空白都当没给。 */
    private String text(JsonNode n, String key) {
        JsonNode v = n.get(key);
        if (v == null || v.isNull()) return null;
        String s = v.asText().trim();
        return s.isEmpty() || s.equals("null") ? null : s;
    }

    /** 安全取整数：模型可能给数字也可能给字符串，转不动就当没给。 */
    private Integer integer(JsonNode n, String key) {
        JsonNode v = n.get(key);
        if (v == null || v.isNull()) return null;
        if (v.isNumber()) return v.asInt();
        try {
            return Integer.valueOf(v.asText().trim());
        } catch (Exception e) {
            return null;
        }
    }

    /** 安全取小数：同上，避免一个脏字段让整条解析失败。 */
    private BigDecimal decimal(JsonNode n, String key) {
        JsonNode v = n.get(key);
        if (v == null || v.isNull()) return null;
        if (v.isNumber()) return v.decimalValue();
        try {
            return new BigDecimal(v.asText().trim());
        } catch (Exception e) {
            return null;
        }
    }

    /** 空值兜底。 */
    private String or(String a, String b) {
        return a == null ? b : a;
    }
}