package com.antai.xiaozhi.auth;

import com.antai.xiaozhi.config.AppProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

/**
 * 手写 JWT（HS256），不引第三方库，方便看清它到底是个什么东西。
 *
 * JWT = base64url(header) + "." + base64url(payload) + "." + base64url(签名)
 * 签名 = HMAC-SHA256(前两段, secret)
 *
 * 三个结论：
 * 1. payload 是「明文 base64」，不是加密，别往里放敏感信息；
 * 2. 服务端只验签名 + exp，不查库，所以是无状态的；
 * 3. 无状态的代价：签发出去的 token 在过期前依然有效，要「立即踢人」得靠
 *    黑名单（Redis）或每次请求查库。
 */
@Component
public class JwtUtil {

    private final ObjectMapper om = new ObjectMapper();
    private final byte[] key;
    private final long ttlSeconds;
    private final Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();

    /** 启动时校验 secret 长度并固定 TTL，配置错直接让应用起不来。 */
    public JwtUtil(AppProperties props) {
        String secret = props.getJwt().getSecret();
        // 空 secret 等于所有人都能伪造 token，启动阶段直接拒绝，而不是运行期才暴露。
        if (secret == null || secret.length() < 16) {
            throw new IllegalStateException("app.jwt.secret 未配置或长度不足 16 位");
        }
        this.key = secret.getBytes(StandardCharsets.UTF_8);
        this.ttlSeconds = props.getJwt().getTtlHours() * 3600L;
    }

    /** 签发 token：header.payload.signature，payload 只放 sub/role/iat/exp。 */
    public String create(Long memberId, String role) {
        long now = System.currentTimeMillis() / 1000;

        //设置头部字段
        ObjectNode header = om.createObjectNode();
        header.put("alg", "HS256");  //编码方式
        header.put("typ", "JWT");    //Token类型

        //设置载荷字段
        ObjectNode payload = om.createObjectNode();
        payload.put("sub", String.valueOf(memberId));  //主题：通常是用户ID
        payload.put("role", role);
        payload.put("iat", now);   //签发时间： issued At Time
        payload.put("exp", now + ttlSeconds);  //设置生存时间

        //进行编码
        String h = encoder.encodeToString(header.toString().getBytes(StandardCharsets.UTF_8));
        String p = encoder.encodeToString(payload.toString().getBytes(StandardCharsets.UTF_8));
        return h + "." + p + "." + sign(h + "." + p);   //完整的Jwt，最后是签名signature
    }

    /**
     * 校验并解析。任何一步不对都返回 null，调用方统一当成「未登录」。
     */
    public Claims parse(String token) {
        if (token == null || token.isEmpty()) {
            return null;
        }
        String[] parts = token.split("[.]");
        if (parts.length != 3) {
            return null;
        }
        String expected = sign(parts[0] + "." + parts[1]);
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                parts[2].getBytes(StandardCharsets.UTF_8))) {
            return null;
        }
        try {
            byte[] raw = Base64.getUrlDecoder().decode(parts[1]);
            JsonNode node = om.readTree(raw);
            long exp = node.path("exp").asLong();
            if (exp < System.currentTimeMillis() / 1000) {
                return null;
            }
            return new Claims(Long.valueOf(node.path("sub").asText()), node.path("role").asText(), exp);
        } catch (Exception e) {
            return null;
        }
    }

    /** HMAC-SHA256 签名，输出 base64url；密钥错误属于部署问题，直接抛运行时异常。 */
    private String sign(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return encoder.encodeToString(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("JWT 签名失败", e);
        }
    }

    /** token 里携带的信息，够用就好，别当成用户表 */
    public record Claims(Long memberId, String role, long exp) {
    }
}