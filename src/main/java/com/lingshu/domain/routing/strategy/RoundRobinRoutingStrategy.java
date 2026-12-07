package com.lingshu.domain.routing.strategy;

import com.lingshu.domain.model.ModelChannel;
import com.lingshu.domain.model.UnifiedChatRequest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/** 策略：加权轮询（单机游标，按 priority 排序后轮转）。 */
public class RoundRobinRoutingStrategy implements IRoutingStrategy {

    private final AtomicLong cursor = new AtomicLong(0);

    @Override
    public String name() {
        return "ROUND_ROBIN";
    }

    @Override
    public List<ModelChannel> select(List<ModelChannel> candidates, UnifiedChatRequest request) {
        List<ModelChannel> ordered = new ArrayList<>(candidates);
        ordered.sort(Comparator.comparingInt(ModelChannel::getPriority));
        if (ordered.isEmpty()) {
            return ordered;
        }
        int shift = (int) (cursor.getAndIncrement() % ordered.size());
        List<ModelChannel> rotated = new ArrayList<>(ordered.size());
        for (int i = 0; i < ordered.size(); i++) {
            rotated.add(ordered.get((i + shift) % ordered.size()));
        }
        return rotated;
    }
}
