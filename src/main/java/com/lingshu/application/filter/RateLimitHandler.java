package com.lingshu.application.filter;

import com.lingshu.domain.model.ExecutionContext;
import com.lingshu.domain.model.UnifiedChatRequest;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 责任链第 2 段：滑动窗口限流。
 *
 * <p>注意：这是【单机内存】实现 —— 计数放在本 JVM 的 ConcurrentHashMap 里，
 * 多实例部署时每个实例各算各的，不做分布式限流（SPEC 约束 A-2）。
 */
public class RateLimitHandler extends AbstractRequestHandler {

    private static final long WINDOW_MS = 60_000L;
    private static final int MAX_PER_WINDOW = 20;

    private final Map<String, Deque<Long>> windows = new ConcurrentHashMap<>();

    @Override
    protected void doHandle(UnifiedChatRequest request, ExecutionContext ctx) {
        String key = request.getApiToken();
        long now = System.currentTimeMillis();
        Deque<Long> window = windows.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (window) {
            while (!window.isEmpty() && now - window.peekFirst() > WINDOW_MS) {
                window.pollFirst();
            }
            if (window.size() >= MAX_PER_WINDOW) {
                throw new ApiException(429, "单机限流触发：每分钟最多 " + MAX_PER_WINDOW + " 次");
            }
            window.addLast(now);
            ctx.trace("责任链", "RateLimitHandler.doHandle()",
                    "滑动窗口 " + window.size() + "/" + MAX_PER_WINDOW + "（单机内存实现）");
        }
    }
}
