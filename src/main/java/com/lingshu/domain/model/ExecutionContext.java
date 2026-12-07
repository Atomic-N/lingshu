package com.lingshu.domain.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.Data;

/** 一次执行的上下文：用户、变量、节点结果与模式追踪日志。 */
@Data
public class ExecutionContext {

    /** 网关入口时刻（System.nanoTime()），由 GatewayTimingInterceptor 写入当前线程。 */
    private static final ThreadLocal<Long> GATEWAY_START = new ThreadLocal<>();

    public static void markGatewayStart() {
        GATEWAY_START.set(System.nanoTime());
    }

    public static long gatewayStartNanos() {
        Long v = GATEWAY_START.get();
        return v == null ? System.nanoTime() : v;
    }

    public static void clearGatewayStart() {
        GATEWAY_START.remove();
    }

    /** 当前线程是否正在调用主渠道：由 FallbackLLMProxy 置位，供适配器判定故障注入。 */
    private static final ThreadLocal<Boolean> PRIMARY_CALL = new ThreadLocal<>();

    public static void markPrimaryCall(boolean primary) {
        PRIMARY_CALL.set(primary);
    }

    public static boolean isPrimaryCall() {
        return Boolean.TRUE.equals(PRIMARY_CALL.get());
    }

    private String requestId;
    private Long userId;
    private String role;
    private String workflowKey;
    private String input;
    private Map<String, Object> variables = new HashMap<>();
    private List<NodeResult> results = new ArrayList<>();
    private List<String> patternTraceLogs = new ArrayList<>();
    private List<ModelChannel> candidateChannels = new ArrayList<>();
    private ModelChannel hitChannel;

    /** 统一格式：[模式名] 类名.方法名(): 动作。 */
    public void trace(String pattern, String location, String action) {
        patternTraceLogs.add("[" + pattern + "] " + location + ": " + action);
    }
}
