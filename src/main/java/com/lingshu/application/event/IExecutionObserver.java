package com.lingshu.application.event;

/** 观察者契约。 */
public interface IExecutionObserver {

    void onEvent(WorkflowEvent event);
}
