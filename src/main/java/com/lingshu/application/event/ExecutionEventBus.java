package com.lingshu.application.event;

import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 观察者模式的 Subject：注册并【同步】分发。
 * publish() 在当前线程依次调用所有观察者，等它们把日志写完才返回，
 * 因此接口一返回就能查到 node_execution_logs（本期不使用 @Async）。
 */
@Component
public class ExecutionEventBus {

    private final List<IExecutionObserver> observers;

    public ExecutionEventBus(List<IExecutionObserver> observers) {
        this.observers = observers;
    }

    public void publish(WorkflowEvent event) {
        for (IExecutionObserver observer : observers) {
            observer.onEvent(event);
        }
    }

    public int observerCount() {
        return observers.size();
    }
}
