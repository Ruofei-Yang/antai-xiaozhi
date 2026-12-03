package com.antai.xiaozhi.service;

import com.antai.xiaozhi.common.BizException;
import com.antai.xiaozhi.common.ErrorCode;
import com.antai.xiaozhi.config.AppProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * 只干一件事：把小程序给的 code 换成 openid。
 *
 * 真实链路：POST/GET https://api.weixin.qq.com/sns/jscode2session
 *          appid + secret + js_code + grant_type=authorization_code
 *          → { openid, session_key, unionid? } 或 { errcode, errmsg }
 *
 * 本机没有 AppSecret，所以默认 mock：不联网，直接返回配置里的 openid，
 * 让整条链路（登录 → 拿 token → 调接口）先跑通。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WxService {

    private static final String URL = "https://api.weixin.qq.com/sns/jscode2session";

    private final AppProperties props;
    private final ObjectMapper om = new ObjectMapper();

    /** 小程序 code → openid；mock 模式直接返回配置账号，生产模式才请求微信。 */
    public String code2Openid(String code) {
        if (code == null || code.isBlank()) {
            throw new BizException(ErrorCode.BAD_PARAM, "缺少 code");
        }
        AppProperties.Wx wx = props.getWx();
        if (wx.isMock()) {
            // 测试专用：code 形如 mock:xxx 时，直接把 xxx 当成 openid。
            // 这样不动配置、不重启也能切换账号：
            //   mock:mock_1   -> 张三（店长）
            //   mock:mock_2   -> 李四（经纪人）
            //   mock:mock_999 -> 查不到，走「未绑定」1003
            // 生产环境 mock=false，这段代码不会执行。
            if (code != null && code.startsWith("mock:")) {
                String openid = code.substring(5);
                log.info("wx mock mode, code={} -> openid={}", code, openid);
                return openid;
            }
            log.info("wx mock mode, code={} -> openid={} (default)", code, wx.getMockOpenid());
            return wx.getMockOpenid();
        }
        if (wx.getAppid() == null || wx.getAppid().isBlank()
                || wx.getSecret() == null || wx.getSecret().isBlank()) {
            throw new BizException(ErrorCode.WX_LOGIN_FAILED, "未配置 AppID/AppSecret，无法调用微信登录");
        }

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(5000);

        // code 来自前端，可能含 + / = 等字符；不编码会把查询串截断。
        String url = URL + "?appid=" + URLEncoder.encode(wx.getAppid(), StandardCharsets.UTF_8)
                + "&secret=" + URLEncoder.encode(wx.getSecret(), StandardCharsets.UTF_8)
                + "&js_code=" + URLEncoder.encode(code, StandardCharsets.UTF_8)
                + "&grant_type=authorization_code";

        try {
            String body = new RestTemplate(factory).getForObject(url, String.class);
            JsonNode node = om.readTree(body);
            if (node.has("errcode") && node.path("errcode").asInt() != 0) {
                throw new BizException(ErrorCode.WX_LOGIN_FAILED,
                        "微信登录失败：" + node.path("errmsg").asText());
            }
            String openid = node.path("openid").asText();
            if (openid == null || openid.isBlank()) {
                throw new BizException(ErrorCode.WX_LOGIN_FAILED, "微信没有返回 openid");
            }
            return openid;
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            log.error("code2session failed", e);
            throw new BizException(ErrorCode.WX_LOGIN_FAILED, "微信登录接口异常");
        }
    }
}