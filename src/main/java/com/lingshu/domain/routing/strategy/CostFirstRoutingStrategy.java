package com.lingshu.domain.routing.strategy;

import com.lingshu.domain.model.ModelChannel;
import com.lingshu.domain.model.UnifiedChatRequest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** 策略：按每千 token 单价升序选主渠道。 */
public class CostFirstRoutingStrategy implements IRoutingStrategy {

    @Override
    public String name() {
        return "COST_FIRST";
    }

    @Override
    public List<ModelChannel> select(List<ModelChannel> candidates, UnifiedChatRequest request) {
        List<ModelChannel> ordered = new ArrayList<>(candidates);
        ordered.sort(Comparator
                .comparing((ModelChannel c) -> c.getCostPer1k() == null ? java.math.BigDecimal.ZERO : c.getCostPer1k())
                .thenComparingInt(ModelChannel::getPriority));
        return ordered;
    }
}
