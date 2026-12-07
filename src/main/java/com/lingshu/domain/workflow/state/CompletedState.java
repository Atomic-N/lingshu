package com.lingshu.domain.workflow.state;

/** 完成态：终态，拒绝一切事件。 */
public class CompletedState implements IWorkflowState {

    @Override
    public String name() {
        return "COMPLETED";
    }

    @Override
    public boolean canTransit(String event) {
        return false;
    }
}
