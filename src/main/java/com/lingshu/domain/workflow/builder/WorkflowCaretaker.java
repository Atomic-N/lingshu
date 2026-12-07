package com.lingshu.domain.workflow.builder;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;

/** 备忘录管理者：保存版本快照栈，支持一键回滚到指定版本。 */
public class WorkflowCaretaker {

    private final Deque<WorkflowMemento> stack = new ArrayDeque<>();

    public synchronized void push(WorkflowMemento memento) {
        if (!stack.isEmpty() && stack.peek().getVersion() == memento.getVersion()) {
            stack.pop();
        }
        stack.push(memento);
    }

    public synchronized Optional<WorkflowMemento> latest() {
        return Optional.ofNullable(stack.peek());
    }

    public synchronized Optional<WorkflowMemento> findByVersion(int version) {
        for (WorkflowMemento memento : stack) {
            if (memento.getVersion() == version) {
                return Optional.of(memento);
            }
        }
        return Optional.empty();
    }

    /** 回滚到「当前版本的上一版」。 */
    public synchronized Optional<WorkflowMemento> previous() {
        List<WorkflowMemento> list = new ArrayList<>(stack);
        if (list.size() < 2) {
            return Optional.empty();
        }
        return Optional.of(list.get(1));
    }

    public synchronized List<WorkflowMemento> history() {
        return new ArrayList<>(stack);
    }
}
