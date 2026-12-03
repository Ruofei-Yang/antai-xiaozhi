package com.antai.xiaozhi.service;

import com.antai.xiaozhi.ai.DeepSeekClient;
import com.antai.xiaozhi.ai.StyleCopy;
import com.antai.xiaozhi.common.BizException;
import com.antai.xiaozhi.common.BoundedCache;
import com.antai.xiaozhi.common.ErrorCode;
import com.antai.xiaozhi.controller.dto.ListingVO;
import com.antai.xiaozhi.repository.ListingRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * 房源文案生成：一次请求处理 N 条房源 × M 种文风。
 *
 * 上游：CopywritingController、PosterService；
 * 下游：ListingRepository 取字段 → DeepSeekClient.chat 一次生成 → 本地有界缓存。
 *
 * 为什么合并成一次调用：系统提示词只算一遍，同一批语气统一，失败也整批降级。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CopywritingService {

    private static final ObjectMapper OM = new ObjectMapper();
    private static final String FENCE = String.valueOf((char) 96).repeat(3);
    public static final List<String> ALL_STYLES = List.of("moments", "group", "pro", "price");

    /** 单批最多 12 条、每条 4 种文风；缓存留 2000 条，防止长期运行无限涨。 */
    private static final int CACHE_SIZE = 2000;
    private static final int MAX_BODY = 300;
    private static final int MAX_POINT = 30;
    private static final int MAX_POINTS = 6;

    private final DeepSeekClient client;
    private final ListingRepository repository;

    /** listingId|style|字段指纹 → 文案；字段一改指纹就变，自动重生成。 */
    private final BoundedCache<String, StyleCopy> cache = new BoundedCache<>(CACHE_SIZE);

    private static final String SYSTEM = """
            你是房产中介门店的文案助手。用户给你若干套房源的结构化字段，你为每套房源生成多种风格的推广文案。

            输出格式（只输出 JSON）：
            {"items":[{"listingId":1,"copies":{"moments":{"body":"正文","points":["卖点1","卖点2"]}}}]}

            可用文风：
            moments  朋友圈：口语化、可带 emoji、适合直接发圈
            group    微信群：信息密集、分行、把关键数据列清楚
            pro      专业简介：书面语、突出数据与产权情况
            price    突出价格：价格前置、强调性价比

            硬性要求：
            1. 只能使用给定字段里出现的信息，不得编造学区、地铁、朝向、面积、楼层；
            2. 不写升值、必卖、包租、投资回报这类承诺；
            3. 不出现业主、客户的姓名和电话；
            4. 每种文风正文不超过 120 字，卖点 3 到 5 条，每条不超过 12 字；
            5. 字段缺失就不提，不要用「暂无」占位。
            """;

    /** 按 id 取房源再生成；id 去重且保持传入顺序。 */
    public Map<Long, Map<String, StyleCopy>> generate(List<Long> ids, List<String> styles) {
        if (ids == null || ids.isEmpty()) {
            throw new BizException(ErrorCode.BAD_PARAM, "请选择房源");
        }
        List<ListingVO> listings = new ArrayList<>();
        for (Long id : new LinkedHashSet<>(ids)) {
            if (id == null) continue;
            listings.add(repository.findById(id)
                    .orElseThrow(() -> new BizException(ErrorCode.BAD_PARAM, "房源不存在：" + id)));
        }
        return generateFor(listings, styles);
    }

    /**
     * 已有房源对象时直接生成，避免调用方再查一遍库（PosterService 走这条）。
     * 返回结果只包含模型真正返回的房源/文风，调用方按需判断缺失。
     */
    public Map<Long, Map<String, StyleCopy>> generateFor(List<ListingVO> listings, List<String> styles) {
        if (listings == null || listings.isEmpty()) {
            throw new BizException(ErrorCode.BAD_PARAM, "请选择房源");
        }
        List<String> useStyles = normalizeStyles(styles);

        // 同一 id 只保留一份，顺序按首次出现。
        Map<Long, ListingVO> byId = new LinkedHashMap<>();
        for (ListingVO v : listings) {
            if (v != null && v.id() != null) byId.putIfAbsent(v.id(), v);
        }
        List<ListingVO> unique = new ArrayList<>(byId.values());
        if (unique.isEmpty()) {
            throw new BizException(ErrorCode.BAD_PARAM, "请选择房源");
        }

        Map<Long, Map<String, StyleCopy>> result = new LinkedHashMap<>();
        // need 存“至少缺一种文风”的房源；partial 先保留已命中的文风，
        // 等模型回来后合并，避免因为缺一种文风把整条缓存都丢掉。
        List<ListingVO> need = new ArrayList<>();
        Map<Long, Map<String, StyleCopy>> partial = new LinkedHashMap<>();
        for (ListingVO v : unique) {
            Map<String, StyleCopy> copy = new LinkedHashMap<>();
            boolean miss = false;
            for (String s : useStyles) {
                StyleCopy c = cache.get(key(v, s));
                if (c == null) {
                    miss = true;
                } else {
                    copy.put(s, c);
                }
            }
            partial.put(v.id(), copy);
            if (miss) need.add(v);
            else result.put(v.id(), copy);
        }
        if (need.isEmpty()) {
            log.info("copywriting cache hit for {} listings", unique.size());
            return fillOrder(result, unique, useStyles);
        }

        // 一次模型调用覆盖所有 miss 的房源；失败由 DeepSeekClient 统一抛 AI_FAILED。
        String user = buildUser(need, useStyles);
        DeepSeekClient.Completion c = client.chat(SYSTEM, user);
        log.info("copywriting done: listings={}, tokens={}+{}, {}ms",
                need.size(), c.promptTokens(), c.completionTokens(), c.latencyMs());

        Map<Long, ListingVO> needById = new LinkedHashMap<>();
        for (ListingVO v : need) needById.put(v.id(), v);

        Map<Long, Map<String, StyleCopy>> fresh = parse(c.content(), useStyles);
        for (Map.Entry<Long, Map<String, StyleCopy>> e : fresh.entrySet()) {
            ListingVO v = needById.get(e.getKey());
            if (v == null) continue; // 模型编了不存在的 id，直接丢弃
            Map<String, StyleCopy> merged = new LinkedHashMap<>(partial.getOrDefault(e.getKey(), Map.of()));
            for (Map.Entry<String, StyleCopy> s : e.getValue().entrySet()) {
                merged.put(s.getKey(), s.getValue());
                cache.put(key(v, s.getKey()), s.getValue());
            }
            result.put(e.getKey(), merged);
        }
        // 模型整条漏掉时，至少把已命中的部分还给调用方；完全没有就留给 fillOrder 丢弃。
        for (ListingVO v : need) {
            if (!result.containsKey(v.id())) {
                Map<String, StyleCopy> copy = partial.get(v.id());
                if (copy != null && !copy.isEmpty()) result.put(v.id(), copy);
            }
        }
        return fillOrder(result, unique, useStyles);
    }

    /** 文风白名单 + 去重保序；重复文风会让模型重复生成、也会让海报多画一遍。 */
    private List<String> normalizeStyles(List<String> styles) {
        List<String> use = (styles == null || styles.isEmpty()) ? ALL_STYLES : styles;
        LinkedHashSet<String> dedup = new LinkedHashSet<>();
        for (String s : use) {
            if (s == null || !ALL_STYLES.contains(s)) {
                throw new BizException(ErrorCode.BAD_PARAM, "不支持的文风：" + s);
            }
            dedup.add(s);
        }
        if (dedup.isEmpty()) {
            throw new BizException(ErrorCode.BAD_PARAM, "请选择文风");
        }
        return new ArrayList<>(dedup);
    }

    /** 按请求顺序和文风顺序整理，前端拿到的结构稳定。 */
    private Map<Long, Map<String, StyleCopy>> fillOrder(Map<Long, Map<String, StyleCopy>> result,
                                                       List<ListingVO> listings, List<String> styles) {
        Map<Long, Map<String, StyleCopy>> ordered = new LinkedHashMap<>();
        for (ListingVO v : listings) {
            Map<String, StyleCopy> m = result.get(v.id());
            if (m == null) continue;
            Map<String, StyleCopy> sorted = new LinkedHashMap<>();
            for (String s : styles) {
                if (m.containsKey(s)) sorted.put(s, m.get(s));
            }
            ordered.put(v.id(), sorted);
        }
        return ordered;
    }

    /** 把结构化房源拼成模型易读的清单；只放提示词允许使用的字段，避免模型自由发挥。 */
    private String buildUser(List<ListingVO> listings, List<String> styles) {
        StringBuilder sb = new StringBuilder();
        sb.append("文风：").append(String.join(",", styles)).append("。\n");
        for (ListingVO v : listings) {
            sb.append("\n房源 listingId=").append(v.id()).append("：");
            sb.append("小区=").append(nz(v.communityName()));
            sb.append("；区域=").append(nz(v.district())).append(" ").append(nz(v.areaName()));
            sb.append("；座栋单元房号=").append(nz(v.building())).append(" ").append(nz(v.unit()))
                    .append(" ").append(nz(v.roomNo()));
            sb.append("；楼层=").append(v.floor() == null ? "" : (v.floor() + "/" + nzNum(v.floorTotal())));
            sb.append("；房型=").append(v.rooms() == null ? "" : (v.rooms() + "室" + nzNum(v.halls()) + "厅"
                    + (v.baths() == null ? "" : v.baths() + "卫")));
            sb.append("；面积=").append(v.area() == null ? "" : v.area() + "平");
            sb.append("；朝向=").append(nz(v.orientation()));
            sb.append("；装修=").append(nz(v.decoration()));
            sb.append("；用途=").append(nz(v.propertyType()));
            sb.append("；售价=").append(v.salePrice() == null ? "" : v.salePrice() + "万");
            sb.append("；租价=").append(v.rentPrice() == null ? "" : v.rentPrice() + "元/月");
            sb.append("；备注=").append(nz(v.remark()));
        }
        return sb.toString();
    }

    /**
     * 解析模型 JSON，并给正文/卖点做长度截断：
     * 模型偶尔不守字数，直接落库或塞进海报会撑破版面。
     */
    private Map<Long, Map<String, StyleCopy>> parse(String content, List<String> styles) {
        Map<Long, Map<String, StyleCopy>> out = new LinkedHashMap<>();
        if (content == null || content.isBlank()) {
            throw new BizException(ErrorCode.AI_FAILED, "文案返回为空");
        }
        String s = content.trim();
        if (s.startsWith(FENCE)) {
            int a = s.indexOf('{');
            int b = s.lastIndexOf('}');
            if (a >= 0 && b > a) s = s.substring(a, b + 1);
        }
        try {
            JsonNode root = OM.readTree(s);
            for (JsonNode item : root.path("items")) {
                long id = item.path("listingId").asLong();
                if (id <= 0) continue;
                JsonNode copies = item.path("copies");
                Map<String, StyleCopy> m = new LinkedHashMap<>();
                for (String style : styles) {
                    JsonNode node = copies.path(style);
                    if (node.isMissingNode()) continue;
                    List<String> points = new ArrayList<>();
                    for (JsonNode p : node.path("points")) {
                        if (points.size() >= MAX_POINTS) break;
                        String point = clip(p.asText(), MAX_POINT);
                        if (!point.isBlank()) points.add(point);
                    }
                    m.put(style, new StyleCopy(clip(node.path("body").asText(), MAX_BODY), points));
                }
                if (!m.isEmpty()) out.put(id, m);
            }
        } catch (Exception e) {
            throw new BizException(ErrorCode.AI_FAILED, "文案返回格式不对");
        }
        if (out.isEmpty()) {
            throw new BizException(ErrorCode.AI_FAILED, "文案返回为空");
        }
        return out;
    }

    /** 缓存键：把提示词里会出现的字段都拼进去，改价/改楼层/改房型都能自动失效。 */
    private String key(ListingVO v, String style) {
        return v.id() + "|" + style
                + "|" + nz(v.communityName()) + "|" + nz(v.district()) + "|" + nz(v.areaName())
                + "|" + nz(v.building()) + "|" + nz(v.unit()) + "|" + nz(v.roomNo())
                + "|" + v.floor() + "|" + v.floorTotal()
                + "|" + v.rooms() + "|" + v.halls() + "|" + v.baths() + "|" + v.balconies()
                + "|" + v.area() + "|" + v.salePrice() + "|" + v.rentPrice()
                + "|" + v.orientation() + "|" + v.decoration() + "|" + v.propertyType()
                + "|" + v.dealType() + "|" + v.propertyNature()
                + "|" + nz(v.remark())
                + "|" + (v.tagNames() == null ? "" : String.join(",", v.tagNames()));
    }

    /** 按字符数截断，防止模型超字数撑破海报/列表。 */
    private String clip(String s, int max) {
        if (s == null) return "";
        String t = s.trim();
        return t.length() <= max ? t : t.substring(0, max);
    }

    /** null → 空串，拼接提示词时不出现 "null"。 */
    private String nz(String s) {
        return s == null ? "" : s;
    }

    /** Integer → 字符串，null 输出空串。 */
    private String nzNum(Integer i) {
        return i == null ? "" : String.valueOf(i);
    }
}