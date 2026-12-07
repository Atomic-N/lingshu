package com.lingshu.domain.workflow.state;

/** 草稿态：只接受 SUBMIT。 */
public class DraftState implements IWorkflowState {

    @Override
    public String name() {
        return "DRAFT";
    }

    @Override
    public boolean canTransit(String event) {
        return "SUBMIT".equals(event);
    }
}
