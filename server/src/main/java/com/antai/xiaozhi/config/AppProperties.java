package com.antai.xiaozhi.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 对应 application.yml 里的 app.* 配置。
 */
@Data
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private Jwt jwt = new Jwt();
    private Wx wx = new Wx();
    private Link link = new Link();
    private Ai ai = new Ai();
    private Media media = new Media();

    @Data
    public static class Jwt {
        // 签名密钥；生产必须放环境变量，不能提交到 git
        private String secret;
        // token 有效期（小时），默认 7 天
        private long ttlHours = 168;
    }

    @Data
    public static class Wx {
        private String appid;
        private String secret;
        // 本地开发不连微信服务器，用 mockOpenid 直接模拟登录
        private boolean mock = true;
        // mock=true 时所有登录都会映射到这个 openid
        private String mockOpenid = "mock_1";
    }

    @Data
    public static class Link {
        private boolean enabled = true;
        // 仅测试环境可打开；线上必须 false，防止 SSRF 访问内网
        private boolean allowPrivate = false;
        private int timeoutMs = 8000;
        private int maxBytes = 512 * 1024;
        // 每个成员每分钟最多解析几个链接
        private int ratePerMinute = 3;
        private int maxTextChars = 5000;
    }

    /** 截图识别与语音转写：都用百炼（DashScope）的 OpenAI 兼容接口 */
    @Data
    public static class Media {
        private String baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1";
        /** 复用 DASHSCOPE_API_KEY */
        private String key = "";
        /** 读截图里的文字与字段 */
        private String vlModel = "qwen3-vl-plus";
        /** 语音转文字 */
        private String asrModel = "qwen3-asr-flash";
        private int timeoutMs = 60000;
    }

    /** 大模型配置：key 走环境变量，别写进 git */
    @Data
    public static class Ai {
        /** 总开关；关掉后 HybridExtractor 直接报错，只有 ruleFallback=true 才悄悄走规则 */
        private boolean enabled = true;
        private String baseUrl = "https://api.deepseek.com";
        /** deepseek-chat 语义理解够用、比 reasoner 快且便宜 */
        private String model = "deepseek-chat";
        /** 优先读环境变量 DEEPSEEK_API_KEY，没配就走 application-local.yml */
        private String apiKey = "";
        private int timeoutMs = 30000;
        private int maxTokens = 800;
        /** 抽取任务要确定性，温度给 0 */
        private double temperature = 0.0;
        /** 模型失败时是否退回规则。默认 false：宁可报错，也不悄悄降级 */
        private boolean ruleFallback = false;
        /** 是否用规则做价格/面积的交叉校验（只加警告，不改字段） */
        private boolean crossCheck = true;
    }
}