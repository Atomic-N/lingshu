package com.lingshu.domain.routing.strategy;

import com.lingshu.domain.model.ExecutionContext;
import com.lingshu.domain.model.ModelChannel;
import com.lingshu.domain.model.UnifiedChatRequest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 策略上下文：按请求里的 strategyType 选择算法并产出有序主备链。 */
public class ModelRoutingEngine {

    private final Map<String, IRoutingStrategy> strategies = new LinkedHashMap<>();

    public ModelRoutingEngine() {
        register(new CostFirstRoutingStrategy());
        register(new LowLatencyRoutingStrategy());
        register(new RoundRobinRoutingStrategy());
    }

    public void register(IRoutingStrategy strategy) {
        strategies.put(strategy.name(), strategy);
    }

    public Map<String, IRoutingStrategy> strategies() {
        return strategies;
    }

    public List<ModelChannel> route(UnifiedChatRequest request, List<ModelChannel> candidates, ExecutionContext ctx) {
        String wanted = request.getStrategyType();
        IRoutingStrategy strategy = wanted == null ? null : strategies.get(wanted.toUpperCase());
        boolean fallback = false;
        if (strategy == null) {
            strategy = strategies.get("COST_FIRST");
            fallback = wanted != null && !wanted.isBlank();
        }
        List<ModelChannel> chain = strategy.select(candidates, request);
        if (ctx != null) {
            ctx.trace("策略", "ModelRoutingEngine.route()",
                    "策略=" + strategy.name() + (fallback ? "（非法输入回落）" : "") + "，候选数=" + chain.size());
        }
        return chain;
    }
}
