package com.antai.xiaozhi.link;

import com.antai.xiaozhi.common.BizException;
import com.antai.xiaozhi.common.ErrorCode;
import com.antai.xiaozhi.config.AppProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URI;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * 抓取一个公开页面。
 *
 * 上游：LinkParseService.parse；
 * 下游：返回正文 HTML 给 HtmlToText.convert，再交给 IntakeService。
 *
 * 合规红线（每条都对应一个代码约束）：
 * 1. 只抓 http/https，且只抓一页，不跟进翻页、不抓列表；
 * 2. 不携带任何 Cookie / 登录态，不模拟点击，不处理验证码 —— 403/登录墙一律返回失败让用户改用粘贴；
 * 3. 不下载图片、视频：只读 text/html，其他 content-type 直接拒绝；
 * 4. User-Agent 使用正常浏览器标识，不伪装成搜索引擎；
 * 5. 有超时、有大小上限，避免把对方站点拖死；
 * 6. 默认禁止内网地址（防 SSRF），重定向的每一跳都重新校验。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LinkFetcher {

    private static final String UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
            + "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36";
    private static final int MAX_REDIRECTS = 3;

    private final AppProperties props;

    /** 抓取结果：最终 URL（重定向后）、纯文本、识别出的平台。 */
    public record Fetched(String url, String text, String platform) {
    }

    /** 抓取入口：校验协议/内网 → 手动跟 3 次重定向 → 只读 text/html → 限量读取。 */
    public Fetched fetch(String rawUrl) {
        AppProperties.Link cfg = props.getLink();
        if (!cfg.isEnabled()) {
            throw new BizException(ErrorCode.LINK_DISABLED, "链接解析未开启");
        }

        URI current = parseAndGuard(rawUrl, cfg.isAllowPrivate());
        // 手动跟随重定向：HttpURLConnection 默认会自动跟随，且不会对跳转目标做内网校验，
        // 攻击者可用 302 把请求引到 127.0.0.1 / 内网服务。这里每一跳都重新 parseAndGuard。
        for (int redirects = 0; redirects <= MAX_REDIRECTS; redirects++) {
            HttpURLConnection http = open(current, cfg);
            try {
                int code = http.getResponseCode();
                if (isRedirect(code)) {
                    String location = http.getHeaderField("Location");
                    if (location == null || location.isBlank()) {
                        throw new BizException(ErrorCode.LINK_FETCH_FAILED, "页面重定向缺少目标地址");
                    }
                    if (redirects == MAX_REDIRECTS) {
                        throw new BizException(ErrorCode.LINK_FETCH_FAILED, "页面重定向次数过多");
                    }
                    URI next;
                    try {
                        next = current.resolve(location);
                    } catch (IllegalArgumentException e) {
                        throw new BizException(ErrorCode.LINK_FETCH_FAILED, "页面重定向地址不合法");
                    }
                    current = parseAndGuard(next.toString(), cfg.isAllowPrivate());
                    continue;
                }
                if (code >= 400) {
                    throw new BizException(ErrorCode.LINK_FETCH_FAILED, explain(code, current.getHost()));
                }

                String contentType = http.getContentType();
                if (contentType == null || !contentType.toLowerCase(Locale.ROOT).contains("text/html")) {
                    throw new BizException(ErrorCode.LINK_FETCH_FAILED, "不是网页内容，已跳过");
                }

                String html;
                try (InputStream in = http.getInputStream()) {
                    html = readLimited(in, cfg.getMaxBytes());
                }
                return new Fetched(current.toString(), html, detectPlatform(current.getHost()));
            } catch (BizException e) {
                throw e;
            } catch (IOException e) {
                log.warn("link fetch failed: {}", e.getMessage());
                throw new BizException(ErrorCode.LINK_FETCH_FAILED,
                        "抓不到这个页面（可能需要登录、有验证码或页面不存在），请改用粘贴文本");
            } finally {
                http.disconnect();
            }
        }
        throw new BizException(ErrorCode.LINK_FETCH_FAILED, "页面重定向次数过多");
    }

    /** 组装 GET 请求；只允许 http/https，关闭自动重定向。 */
    private HttpURLConnection open(URI uri, AppProperties.Link cfg) {
        try {
            URLConnection conn = uri.toURL().openConnection();
            if (!(conn instanceof HttpURLConnection http)) {
                throw new BizException(ErrorCode.LINK_FETCH_FAILED, "不支持这个链接类型");
            }
            http.setInstanceFollowRedirects(false);
            http.setConnectTimeout(cfg.getTimeoutMs());
            http.setReadTimeout(cfg.getTimeoutMs());
            http.setRequestProperty("User-Agent", UA);
            http.setRequestProperty("Accept", "text/html,application/xhtml+xml");
            http.setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9");
            http.setRequestProperty("Accept-Encoding", "identity");
            http.setUseCaches(false);
            // 不发送任何 Cookie，也不保存 —— 不持有任何登录态
            http.setRequestProperty("Cookie", "");
            return http;
        } catch (BizException e) {
            throw e;
        } catch (IOException e) {
            throw new BizException(ErrorCode.LINK_FETCH_FAILED, "链接打不开");
        }
    }

    /** 需要手动处理的 3xx；每一跳都要重新做内网校验。 */
    private boolean isRedirect(int code) {
        return code == 301 || code == 302 || code == 303 || code == 307 || code == 308;
    }

    /** 解析并校验 URL：只允许 http/https、必须有 host、默认禁止内网。 */
    private URI parseAndGuard(String rawUrl, boolean allowPrivate) {
        URI uri;
        try {
            uri = URI.create(rawUrl.trim());
        } catch (Exception e) {
            throw new BizException(ErrorCode.BAD_PARAM, "链接格式不对");
        }
        String scheme = uri.getScheme();
        if (scheme == null || !(scheme.equals("http") || scheme.equals("https"))) {
            throw new BizException(ErrorCode.BAD_PARAM, "只支持 http/https 链接");
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new BizException(ErrorCode.BAD_PARAM, "链接缺少域名");
        }
        if (!allowPrivate && isPrivateHost(host)) {
            throw new BizException(ErrorCode.BAD_PARAM, "不允许访问内网地址");
        }
        return uri;
    }

    /** 内网/回环/链路本地地址一律拒绝，防止被当成跳板 */
    private boolean isPrivateHost(String host) {
        try {
            for (InetAddress addr : InetAddress.getAllByName(host)) {
                if (addr.isLoopbackAddress() || addr.isSiteLocalAddress()
                        || addr.isLinkLocalAddress() || addr.isAnyLocalAddress()
                        || addr.isMulticastAddress()) {
                    return true;
                }
            }
        } catch (Exception e) {
            return true;
        }
        return false;
    }

    /** 精确按字节上限截断：旧实现按 8KB 块写入，实际可能超出上限一块。 */
    private String readLimited(InputStream in, int maxBytes) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        int remaining = maxBytes;
        while (remaining > 0) {
            int n = in.read(chunk, 0, Math.min(chunk.length, remaining));
            if (n < 0) break;
            buf.write(chunk, 0, n);
            remaining -= n;
        }
        return buf.toString(StandardCharsets.UTF_8);
    }

    /** 把「为什么抓不到」说清楚，而不是丢一句通用报错 */
    private String explain(int status, String host) {
        String platform = detectPlatform(host);
        if (status == 403 || status == 401) {
            if (platform.equals("小红书")) {
                return "小红书正文需要登录才能看，按合规要求不绕过登录，请把帖子正文复制粘贴进来";
            }
            return "该页面拒绝访问（" + status + "），请在页面上把房源文字复制过来";
        }
        if (status == 404) {
            return "链接打不开（404），可能已删除或链接不完整";
        }
        return "该页面返回 " + status + "，无法读取";
    }

    /** 按域名识别来源平台，仅用于提示文案，不参与抓取逻辑。 */
    private String detectPlatform(String host) {
        if (host == null) return "未知";
        String h = host.toLowerCase(Locale.ROOT);
        if (h.contains("xiaohongshu") || h.contains("xhslink")) return "小红书";
        if (h.contains("ke.com") || h.contains("lianjia")) return "贝壳";
        if (h.contains("anjuke")) return "安居客";
        if (h.contains("58.com")) return "58同城";
        return host;
    }
}