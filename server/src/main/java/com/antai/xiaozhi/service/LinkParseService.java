package com.antai.xiaozhi.service;

import com.antai.xiaozhi.common.BizException;
import com.antai.xiaozhi.common.ErrorCode;
import com.antai.xiaozhi.config.AppProperties;
import com.antai.xiaozhi.controller.dto.IntakeResult;
import com.antai.xiaozhi.controller.dto.ListingDraft;
import com.antai.xiaozhi.link.HtmlToText;
import com.antai.xiaozhi.link.LinkFetcher;
import com.antai.xiaozhi.link.LinkRateLimiter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 链接解析：限流 → 抓一页 → 转文本 → 统一抽取管线（补来源后落库）。
 *
 * 上游：LinkIntakeController 校验登录/URL 后调用；
 * 下游：LinkFetcher 抓取、HtmlToText 转文本、IntakeService 抽取并写 intake_task。
 *
 * 三个边界：
 * 1. 一次一个链接，进来就抓一次，不重试、不翻页；
 * 2. 页面里的图片/视频一律不下载、不保存；
 * 3. 联系方式只保留打码后的形式，不落原始号码。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LinkParseService {

    private static final Pattern P_PHONE = Pattern.compile("(1[3-9][0-9]{9})");
    private static final Pattern P_DATE = Pattern.compile("([0-9]{4}-[0-9]{2}-[0-9]{2})");
    private static final Pattern P_DATE_CN = Pattern.compile("([0-9]{1,2})月([0-9]{1,2})日");

    private final LinkRateLimiter rateLimiter;
    private final LinkFetcher fetcher;
    private final HtmlToText htmlToText;
    private final IntakeService intakeService;
    private final AppProperties props;

    /**
     * 链接录入：限流 → 抓 HTML → 转纯文本 → 截断 → 交给 IntakeService 统一解析。
     * enrich 通过 transform 在 persist 前执行，保证最终 parsed_json 带来源/电话/日期。
     */
    public IntakeResult parse(Long memberId, String reqId, String url) {
        rateLimiter.check(memberId);

        LinkFetcher.Fetched fetched = fetcher.fetch(url);
        String text = htmlToText.convert(fetched.text());
        int max = props.getLink().getMaxTextChars();
        if (text.length() > max) {
            text = text.substring(0, max);
        }
        if (text.length() < 60) {
            throw new BizException(ErrorCode.LINK_EMPTY,
                    "页面几乎没有可读文字，可能被登录墙或验证码挡住，请改用粘贴文本");
        }

        // enrich 通过 transform 在 persist 之前执行：补全平台/电话/发布日期后再落库。
        final String pageText = text; // lambda 只能捕获不再变化的局部变量
        return intakeService.intakeFromText(reqId, pageText, fetched.url(), "link",
                base -> enrich(base, fetched.platform(), pageText));
    }

    /** 链接特有信息（来源、联系电话、发布时间）合并进草稿备注；此方法在落库前执行。 */
    private IntakeResult enrich(IntakeResult base, String platform, String text) {
        List<String> warnings = new ArrayList<>(base.warnings());
        List<String> notes = new ArrayList<>();

        notes.add("来源：" + platform);

        Matcher phone = P_PHONE.matcher(text);
        if (phone.find()) {
            notes.add("联系：" + mask(phone.group(1)));
            warnings.add("页面含手机号，已打码保存，请核对后再录入");
        }

        Matcher date = P_DATE.matcher(text);
        if (date.find()) {
            notes.add("发布：" + date.group(1));
        } else {
            Matcher cn = P_DATE_CN.matcher(text);
            if (cn.find()) {
                notes.add("发布：" + cn.group(1) + "月" + cn.group(2) + "日");
            }
        }

        ListingDraft d = base.draft();
        String oldRemark = d.remark();
        if (oldRemark != null && !oldRemark.isBlank()) {
            notes.add(oldRemark);
        }
        ListingDraft merged = new ListingDraft(
                d.crmNo(), d.dealType(), d.propertyType(), d.district(), d.areaName(),
                d.communityName(), d.building(), d.unit(), d.roomNo(), d.floor(), d.floorTotal(),
                d.rooms(), d.halls(), d.baths(), d.balconies(), d.area(), d.orientation(),
                d.decoration(), d.propertyNature(), d.salePrice(), d.rentPrice(),
                String.join("；", notes));

        String status = warnings.isEmpty() ? base.status() : "partial";
        return new IntakeResult(base.taskId(), base.reqId(), status, merged,
                base.confidence(), warnings, base.matched(), base.dedupe(),
                base.sourceUrl(), base.engine());
    }

    /** 138****8888，只保留可核对的部分 */
    private String mask(String phone) {
        if (phone.length() != 11) return "***";
        return phone.substring(0, 3) + "****" + phone.substring(7);
    }
}