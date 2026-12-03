package com.antai.xiaozhi.service;

import com.antai.xiaozhi.controller.dto.ListingDraft;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 规则版解析器（阶段二）。
 *
 * 定位：不是「聪明」，是「可解释、可测试、零成本」。
 * 大模型接进来之后，它仍然有两个用武之地：
 *   1. 模型超时/失败时的降级路径；
 *   2. 模型输出的交叉校验（模型给的价格和正则抓到的不一致 → 标红）。
 */
@Component
public class RuleParser {

    private static final Pattern P_AREA = Pattern.compile("([0-9]+(?:[.][0-9]+)?)[ ]*(?:㎡|平米|平方米|平)");
    private static final Pattern P_PRICE = Pattern.compile("([0-9]+(?:[.][0-9]+)?)[ ]*万");
    private static final Pattern P_RENT = Pattern.compile("([0-9]+(?:[.][0-9]+)?)[ ]*元[ ]*[/]?[ ]*月");
    private static final Pattern P_LAYOUT =
            Pattern.compile("([0-9])[ ]*室[ ]*([0-9])[ ]*厅(?:[ ]*([0-9])[ ]*卫)?(?:[ ]*([0-9])[ ]*阳台)?");
    private static final Pattern P_FLOOR = Pattern.compile("([0-9]+)[ ]*[/][ ]*([0-9]+)[ ]*层");
    // 座栋/单元保留 CRM 的原始写法（55号、2单元），否则去重键和库里对不上
    private static final Pattern P_BUILDING = Pattern.compile("([0-9]+[ ]*(?:号楼|栋|幢|号))");
    private static final Pattern P_UNIT = Pattern.compile("([0-9]+[ ]*单元)");
    private static final Pattern P_ROOM = Pattern.compile("单元[ ]*([0-9A-Za-z]{1,6})");
    private static final Pattern P_CRM = Pattern.compile("(FY-[0-9]{2}-[0-9]{4})");
    private static final Pattern P_DECOR = Pattern.compile("(毛坯|简装|中装|精装|豪装|精装修)");
    private static final Pattern P_USAGE = Pattern.compile("(住宅|别墅|公寓|商铺|写字楼)");
    private static final Pattern P_ORIENT = Pattern.compile("(?:朝向|朝)[ ]*(南北|东南|西南|东北|西北|东西|南|北|东|西)");
    private static final Pattern P_ORIENT2 = Pattern.compile("(南北通透|坐北朝南|坐南朝北|南北|东南|西南|东北|西北)");
    private static final Pattern P_NATURE = Pattern.compile("(商品房|房改房|经济适用房|公房|私房)");
    private static final Pattern P_VISIT = Pattern.compile("带看[ ]*[(（]([0-9]+)[)）]");

    /** 规则解析结果：草稿 + 置信度 + 警告 + 命中的字段。 */
    public record Outcome(ListingDraft draft, Map<String, Double> confidence,
                          List<String> warnings, List<String> matched) {
    }

    /** 规则解析主流程：逐字段正则 → 补默认值 → 算单价 → 生成 warnings/置信度。 */
    public Outcome parse(String raw) {
        String text = raw == null ? "" : raw.trim();
        Map<String, Double> conf = new LinkedHashMap<>();
        List<String> matched = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        String crmNo = one(P_CRM, text, 1);
        String community = guessCommunity(text);
        String dealType = text.contains("出租") || (text.contains("租") && !text.contains("出售"))
                ? "出租" : "出售";
        String usage = or(one(P_USAGE, text, 1), "住宅");

        // 页面里「1室1厅」可能先出现在标题、后出现在正文；
        // 取「信息最全」的那一次匹配，而不是第一次匹配。
        Matcher m = P_LAYOUT.matcher(text);
        Integer rooms = null, halls = null, baths = null, balconies = null;
        int best = -1;
        while (m.find()) {
            int score = 1;
            if (m.group(3) != null) score++;
            if (m.group(4) != null) score++;
            if (score > best) {
                best = score;
                rooms = num(m.group(1));
                halls = num(m.group(2));
                baths = m.group(3) == null ? null : num(m.group(3));
                balconies = m.group(4) == null ? null : num(m.group(4));
            }
        }
        if (rooms != null) matched.add("房型");

        BigDecimal area = dec(P_AREA, text);
        if (area != null) matched.add("面积");

        BigDecimal sale = dec(P_PRICE, text);
        if (sale != null && "出售".equals(dealType)) matched.add("售价");

        BigDecimal rent = dec(P_RENT, text);
        if (rent != null) {
            dealType = "出租";
            matched.add("租价");
        }

        Integer floor = null, floorTotal = null;
        m = P_FLOOR.matcher(text);
        if (m.find()) {
            floor = num(m.group(1));
            floorTotal = num(m.group(2));
            matched.add("楼层");
        }

        String building = one(P_BUILDING, text, 1);
        if (building != null) {
            building = building.replace(" ", "");
            matched.add("座栋");
        }
        String unit = one(P_UNIT, text, 1);
        if (unit != null) {
            unit = unit.replace(" ", "");
            matched.add("单元");
        }
        String roomNo = one(P_ROOM, text, 1);
        if (roomNo != null) matched.add("房号");

        String decoration = one(P_DECOR, text, 1);
        if ("精装修".equals(decoration)) decoration = "精装";
        if (decoration != null) matched.add("装修");

        String orientation = one(P_ORIENT, text, 1);
        if (orientation == null) orientation = one(P_ORIENT2, text, 1);
        if (orientation != null) matched.add("朝向");

        String nature = one(P_NATURE, text, 1);
        if (nature != null) matched.add("产权");

        Integer visits = null;
        m = P_VISIT.matcher(text);
        if (m.find()) visits = num(m.group(1));

        if (community != null) matched.add("小区");
        if (crmNo != null) matched.add("编号");

        // 计算单价并做交叉校验：售价(万)*10000/面积
        Integer unitPrice = null;
        if (sale != null && area != null && area.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal calc = sale.multiply(new BigDecimal("10000"))
                    .divide(area, 0, RoundingMode.HALF_UP);
            // 极端组合可能超过 int；超过就当没算出来，别让负数单价流到前端。
            if (calc.compareTo(BigDecimal.valueOf(Integer.MAX_VALUE)) <= 0) {
                unitPrice = calc.intValue();
            }
        }

        // 置信度：规则命中给固定分，缺失给 0
        put(conf, "community", community, 0.9);
        put(conf, "area", area, 0.9);
        put(conf, "salePrice", sale, 0.9);
        put(conf, "rentPrice", rent, 0.9);
        put(conf, "layout", rooms, 0.85);
        put(conf, "floor", floor, 0.8);
        put(conf, "roomNo", roomNo, 0.8);
        put(conf, "decoration", decoration, 0.85);
        put(conf, "orientation", orientation, 0.75);

        if (community == null) warnings.add("小区名未识别，去重依赖它，请手动填写");
        if (area == null) warnings.add("面积未识别");
        if (sale == null && rent == null) warnings.add("售价/租价都未识别");
        if (rooms == null) warnings.add("房型未识别");
        if (floor != null && floorTotal != null && floor > floorTotal) {
            warnings.add("楼层 " + floor + " 大于总层数 " + floorTotal + "，请核对");
        }
        if (sale != null && area != null && unitPrice != null) {
            // 单价与「万元/㎡」常识区间比对：1000 以下或 200000 以上多半是解析错位
            if (unitPrice < 1000 || unitPrice > 200000) {
                warnings.add("算出的单价 " + unitPrice + " 元/㎡ 偏离常识，售价或面积可能解析错");
            }
        }
        if (matched.isEmpty()) warnings.add("没有抽取到任何字段");

        ListingDraft draft = new ListingDraft(
                crmNo, dealType, usage, null, null, community,
                building, unit, roomNo, floor, floorTotal,
                rooms, halls, baths, balconies, area, orientation, decoration, nature,
                sale, rent, visits == null ? null : "带看 " + visits + " 次");
        return new Outcome(draft, conf, warnings, matched);
    }

    /** 命中给固定置信度，缺失给 0；confidence 只用于前端提示，不参与入库判断。 */
    private void put(Map<String, Double> conf, String key, Object value, double score) {
        conf.put(key, value == null ? 0.0 : score);
    }

    /** 从文本开头猜小区：截到第一个数字/房型词/标点，去掉常见营销前缀。 */
    private String guessCommunity(String text) {
        String head = text;
        int idx = -1;
        for (int i = 0; i < head.length(); i++) {
            char c = head.charAt(i);
            if (c >= '0' && c <= '9') { idx = i; break; }
        }
        if (idx > 0) head = head.substring(0, idx);
        for (String mark : new String[]{"【", "】", "[", "]", "「", "」", "（", "）"}) {
            head = head.replace(mark, " ");
        }
        for (String prefix : new String[]{"出租", "出售", "急售", "整租", "合租", "房东直租", "房东",
                "个人", "新上", "推荐", "优质房源", "精选房源", "精选", "独家", "好房", "笋盘", "诚售", "房源"}) {
            while (head.startsWith(prefix)) head = head.substring(prefix.length());
        }
        for (String cut : new String[]{"室", "厅", "栋", "单元", "平"}) {
            int p = head.indexOf(cut);
            if (p > 0) head = head.substring(0, p);
        }
        head = head.trim().replace(" ", "").replace("，", "").replace(",", "");
        if (head.isEmpty()) return null;
        return head.length() > 20 ? head.substring(0, 20) : head;
    }

    /** 取第一个匹配的第 group 组，没命中返回 null。 */
    private String one(Pattern p, String text, int group) {
        Matcher m = p.matcher(text);
        return m.find() ? m.group(group) : null;
    }

    /** 正则取小数；空值不转 BigDecimal，避免 NumberFormatException。 */
    private BigDecimal dec(Pattern p, String text) {
        String v = one(p, text, 1);
        return v == null ? null : new BigDecimal(v);
    }

    /** 正则取整数；调用方保证 v 只含数字。 */
    private Integer num(String v) {
        return v == null ? null : Integer.valueOf(v);
    }

    /** 空值兜底：a 为空时用 b。 */
    private String or(String a, String b) {
        return a == null ? b : a;
    }
}