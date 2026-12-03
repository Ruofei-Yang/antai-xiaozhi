package com.antai.xiaozhi.link;

import com.antai.xiaozhi.common.BizException;
import com.antai.xiaozhi.common.ErrorCode;
import com.antai.xiaozhi.config.AppProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 按人限流：每分钟最多 N 次（默认 3），模拟人类操作速度。
 *
 * 上游：LinkParseService.parse；
 * 下游：放行后 LinkFetcher.fetch 才会真正发请求。
 *
 * 用滑动窗口而不是固定窗口：固定窗口会在整分钟边界放行两倍的量。
 * 定期清理空队列，否则每个登录过的成员都会在 Map 里留一条永久记录。
 */
@Component
@RequiredArgsConstructor
public class LinkRateLimiter {

    private static final long WINDOW_MS = 60_000L;

    private final AppProperties props;
    private final Map<Long, Deque<Long>> hits = new ConcurrentHashMap<>();
    private final AtomicLong checks = new AtomicLong();

    /** 放行一次或抛 RATE_LIMITED；队列按成员隔离，窗口内计数。 */
    public void check(Long memberId) {
        if (memberId == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "未登录");
        }
        int limit = props.getLink().getRatePerMinute();
        long now = System.currentTimeMillis();

        // 每 256 次检查清理一次过期队列；不用定时线程，避免多一个后台组件。
        if ((checks.incrementAndGet() & 255) == 0) {
            cleanup(now);
        }

        Deque<Long> q = hits.computeIfAbsent(memberId, k -> new ArrayDeque<>());
        synchronized (q) {
            while (!q.isEmpty() && now - q.peekFirst() > WINDOW_MS) {
                q.pollFirst();
            }
            if (q.size() >= limit) {
                long wait = (WINDOW_MS - (now - q.peekFirst())) / 1000 + 1;
                throw new BizException(ErrorCode.RATE_LIMITED,
                        "操作太快了，链接解析每分钟最多 " + limit + " 次，请 " + wait + " 秒后再试");
            }
            q.addLast(now);
        }
    }

    /** 队列里最后一次操作都已超出窗口，说明这个成员不再活跃，整条移除。 */
    private void cleanup(long now) {
        hits.entrySet().removeIf(e -> {
            Deque<Long> q = e.getValue();
            synchronized (q) {
                return q.isEmpty() || now - q.peekLast() > WINDOW_MS;
            }
        });
    }
}