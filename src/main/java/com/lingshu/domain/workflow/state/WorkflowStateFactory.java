package com.lingshu.domain.workflow.state;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 工厂：按 status 字符串还原状态对象。
 * 仓储与仓储实现里禁止写 status 的 switch，一律走这里。
 */
public class WorkflowStateFactory {

    private static final Map<String, IWorkflowState> REGISTRY = new LinkedHashMap<>();

    static {
        register(new DraftState());
        register(new RunningState());
        register(new PausedState());
        register(new CompletedState());
        register(new FailedState());
    }

    private WorkflowStateFactory() {
    }

    private static void register(IWorkflowState state) {
        REGISTRY.put(state.name(), state);
    }

    public static IWorkflowState of(String status) {
        if (status == null) {
            return REGISTRY.get("DRAFT");
        }
        IWorkflowState state = REGISTRY.get(status.toUpperCase());
        if (state == null) {
            throw new IllegalStateException("非法状态：" + status);
        }
        return state;
    }

    public static boolean supports(String status) {
        return status != null && REGISTRY.containsKey(status.toUpperCase());
    }
}
