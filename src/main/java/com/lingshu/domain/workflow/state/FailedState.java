package com.lingshu.domain.workflow.state;

/** 失败态：终态，拒绝一切事件。 */
public class FailedState implements IWorkflowState {

    @Override
    public String name() {
        return "FAILED";
    }

    @Override
    public boolean canTransit(String event) {
        return false;
    }
}
