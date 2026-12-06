package com.antai.xiaozhi.ai;

import com.antai.xiaozhi.common.BizException;
import com.antai.xiaozhi.common.BoundedCache;
import com.antai.xiaozhi.common.ErrorCode;
import com.antai.xiaozhi.common.Texts;
import com.antai.xiaozhi.config.AppProperties;
import com.antai.xiaozhi.service.RuleParser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 房源字段抽取：默认只用大模型，规则引擎只做可选兜底和交叉校验。
 *
 * 上游：IntakeService 拿到文本后调用；
 * 下游：AiParser 调 DeepSeek，RuleParser 本地正则，结果封装成 Extraction 回到 IntakeService。
 *
 * 两个开关（application.yml）：
 *   app.ai.rule-fallback=false  模型失败直接报错，不偷偷用规则顶替
 *   app.ai.cross-check=true     仍在本地跑规则，只比对价格/面积，对不上就加警告
 *
 * 为什么保留交叉校验：模型读错价格是最贵的错误，两条独立路径给出同样数字才敢入库。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class HybridExtractor {

    private static final int MAX_TEXT_CHARS = 5000;
    private static final int MAX_CACHE_ENTRIES = 200;

    private final RuleParser ruleParser;
    private final AiParser aiParser;
    private final AppProperties props;

    /**
     * 同一段文字只调一次模型：省额度，也让结果稳定。
     * 上限 200 条，超出淘汰最久未用的文本，避免长文本常驻内存。
     */
    private final BoundedCache<String, Extraction> cache = new BoundedCache<>(MAX_CACHE_ENTRIES);

    /** 查询缓存；未命中才真正抽取。 */
    public Extraction extract(String text) {
        //这个require方法是差错检验，写的还挺细的
        String safeText = Texts.require(text, MAX_TEXT_CHARS, "解析文本");

        //？？这里太高深了我根本不知道在干什么，你直接看抽取方法吧
        return cache.computeIfAbsent(safeText, this::doExtract);
    }

    /** 真正抽取：模型可用则走模型，失败按配置决定报错或降级规则。 */
    private Extraction doExtract(String text) {
        AppProperties.Ai ai = props.getAi();
        boolean aiReady = ai.isEnabled() && ai.getApiKey() != null && !ai.getApiKey().isBlank();

        if (!aiReady) {
            if (ai.isRuleFallback()) {
                return ruleResult(text, "未启用大模型，已使用本地规则");
            }
            throw new BizException(ErrorCode.AI_FAILED,
                    "未配置大模型，无法解析房源。请配置 API Key，或打开 app.ai.rule-fallback");
        }

        try {
            Extraction aiOut = aiParser.extract(text);
            return ai.isCrossCheck() ? crossCheck(aiOut, text) : aiOut;
        } catch (BizException e) {
            log.warn("ai extract failed: {}", e.getMessage());
            if (ai.isRuleFallback()) {
                return ruleResult(text, "大模型解析失败（" + e.getMessage() + "），已使用本地规则");
            }
            throw e;
        }
    }

    /** 规则兜底：仍返回标准 Extraction，调用方无需区分来源。 */
    private Extraction ruleResult(String text, String note) {
        RuleParser.Outcome rule = ruleParser.parse(text);
        List<String> warnings = new ArrayList<>(rule.warnings());
        warnings.add(note);
        return new Extraction(rule.draft(), rule.confidence(), warnings, rule.matched(), "rule-fallback");
    }

    /** 只加警告，不改字段：模型结果才是录用结果。 */
    private Extraction crossCheck(Extraction aiOut, String text) {
        RuleParser.Outcome rule;
        try {
            rule = ruleParser.parse(text);
        } catch (Exception e) {
            return aiOut;
        }
        var a = aiOut.draft();
        var r = rule.draft();
        List<String> warnings = new ArrayList<>(aiOut.warnings());

        if (a.salePrice() != null && r.salePrice() != null
                && a.salePrice().subtract(r.salePrice()).abs()
                .compareTo(r.salePrice().multiply(new BigDecimal("0.01"))) > 0) {
            warnings.add("售价待核对：模型读到 " + a.salePrice() + " 万，原文规则匹配到 "
                    + r.salePrice() + " 万");
        }
        if (a.area() != null && r.area() != null
                && a.area().subtract(r.area()).abs()
                .compareTo(r.area().multiply(new BigDecimal("0.02"))) > 0) {
            warnings.add("面积待核对：模型读到 " + a.area() + "，原文规则匹配到 " + r.area());
        }
        if (warnings.size() == aiOut.warnings().size()) {
            return aiOut;
        }
        return new Extraction(a, aiOut.confidence(), warnings, aiOut.matched(), aiOut.engine());
    }
}
