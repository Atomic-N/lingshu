package com.lingshu.application.event;

import java.math.BigDecimal;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/** 观察者 1：累加每个实例的 token 与金额，供接口回显账单。 */
@Component
public class TokenBillingObserver implements IExecutionObserver {

    private final Map<Long, long[]> tokens = new ConcurrentHashMap<>();
    private final Map<Long, BigDecimal> cost = new ConcurrentHashMap<>();

    @Override
    public void onEvent(WorkflowEvent event) {
        Long id = event.getInstanceId();
        long[] acc = tokens.computeIfAbsent(id, k -> new long[2]);
        synchronized (acc) {
            acc[0] += event.getPromptTokens();
            acc[1] += event.getCompletionTokens();
        }
        BigDecimal add = event.getCost() == null ? BigDecimal.ZERO : event.getCost();
        cost.merge(id, add, BigDecimal::add);
    }

    public long promptTokens(Long instanceId) {
        long[] acc = tokens.get(instanceId);
        return acc == null ? 0L : acc[0];
    }

    public long completionTokens(Long instanceId) {
        long[] acc = tokens.get(instanceId);
        return acc == null ? 0L : acc[1];
    }

    public BigDecimal totalCost(Long instanceId) {
        return cost.getOrDefault(instanceId, BigDecimal.ZERO);
    }
}
