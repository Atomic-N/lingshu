package com.lingshu.domain.workflow.state;

import com.lingshu.domain.model.WorkflowInstance;

/** 状态模式：每个状态自己判定能否接受事件，非法迁移一律拦截。 */
public interface IWorkflowState {

    String name();

    boolean canTransit(String event);

    default void onEnter(WorkflowInstance instance) {
        instance.setStatus(name());
    }

    default void onExit(WorkflowInstance instance) {
        // 默认无需处理
    }
}
