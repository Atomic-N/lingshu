package com.lingshu.domain.workflow.state;

/** 运行态：接受 PAUSE / COMPLETE / FAIL。 */
public class RunningState implements IWorkflowState {

    @Override
    public String name() {
        return "RUNNING";
    }

    @Override
    public boolean canTransit(String event) {
        return "PAUSE".equals(event) || "COMPLETE".equals(event) || "FAIL".equals(event);
    }
}
