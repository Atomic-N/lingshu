package com.lingshu.domain.workflow.state;

/** 暂停态：接受 RESUME / FAIL。 */
public class PausedState implements IWorkflowState {

    @Override
    public String name() {
        return "PAUSED";
    }

    @Override
    public boolean canTransit(String event) {
        return "RESUME".equals(event) || "FAIL".equals(event);
    }
}
