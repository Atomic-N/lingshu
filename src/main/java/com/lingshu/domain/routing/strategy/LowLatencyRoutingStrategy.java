package com.lingshu.domain.routing.strategy;

import com.lingshu.domain.model.ModelChannel;
import com.lingshu.domain.model.UnifiedChatRequest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** 策略：按平均延迟升序选主渠道。 */
public class LowLatencyRoutingStrategy implements IRoutingStrategy {

    @Override
    public String name() {
        return "LOW_LATENCY";
    }

    @Override
    public List<ModelChannel> select(List<ModelChannel> candidates, UnifiedChatRequest request) {
        List<ModelChannel> ordered = new ArrayList<>(candidates);
        ordered.sort(Comparator.comparingInt(ModelChannel::getAvgLatencyMs)
                .thenComparingInt(ModelChannel::getPriority));
        return ordered;
    }
}
