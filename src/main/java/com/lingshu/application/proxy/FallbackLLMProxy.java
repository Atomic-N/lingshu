package com.lingshu.application.proxy;

import com.lingshu.domain.model.ExecutionContext;
import com.lingshu.domain.model.ModelChannel;
import com.lingshu.domain.model.UnifiedChatRequest;
import com.lingshu.domain.model.UnifiedChatResponse;
import com.lingshu.domain.port.ILLMClient;
import java.util.List;
import java.util.Map;

/**
 * 代理模式：持有 Map&lt;provider, ILLMClient&gt;，主渠道异常时静默切备用。
 * 只依赖 domain.port.ILLMClient 与 domain 模型，不 import 任何 infrastructure 类。
 */
public class FallbackLLMProxy implements ILLMClient {

    private final Map<String, ILLMClient> adapters;

    public FallbackLLMProxy(Map<String, ILLMClient> adapters) {
        this.adapters = adapters;
    }

    @Override
    public UnifiedChatResponse chat(UnifiedChatRequest request, ModelChannel channel) {
        return adapterOf(channel).chat(request, channel);
    }

    @Override
    public UnifiedChatResponse chatChain(UnifiedChatRequest request, List<ModelChannel> chain, ExecutionContext ctx) {
        if (chain == null || chain.isEmpty()) {
            throw new IllegalStateException("候选渠道为空");
        }
        ModelChannel primary = chain.get(0);
        ModelChannel backup = chain.size() > 1 ? chain.get(1) : null;
        long t0 = ExecutionContext.gatewayStartNanos();
        long t1 = System.nanoTime();

        ctx.trace("代理", "FallbackLLMProxy.chatChain()", "主渠道 " + primary.getProvider() + " 开始，t1=" + (t1 - t0) / 1_000_000 + "ms");
        try {
            ExecutionContext.markPrimaryCall(true);
            UnifiedChatResponse response = adapterOf(primary).chat(request, primary);
            response.setGatewayCostMs(ms(t0, t1));
            response.setFallbackCostMs(0L);
            ctx.trace("代理", "FallbackLLMProxy.chatChain()", "主渠道成功，gateway_cost_ms=" + response.getGatewayCostMs());
            return response;
        } catch (RuntimeException ex) {
            long t2 = System.nanoTime();
            if (backup == null) {
                ctx.trace("代理", "FallbackLLMProxy.chatChain()", "主渠道失败且无备用渠道，向上抛出");
                throw ex;
            }
            ctx.trace("代理", "FallbackLLMProxy.chatChain()",
                    "捕获主渠道异常 " + ex.getClass().getSimpleName() + "，t2 计时开始，切换 " + backup.getProvider());
            long t3 = System.nanoTime();
            ExecutionContext.markPrimaryCall(false);
            UnifiedChatResponse response = adapterOf(backup).chat(request, backup);
            response.setGatewayCostMs(ms(t0, t1));
            response.setFallbackCostMs(ms(t2, t3));
            ctx.trace("代理", "FallbackLLMProxy.chatChain()",
                    "备用渠道成功，fallback_cost_ms=" + response.getFallbackCostMs());
            return response;
        }
    }

    private ILLMClient adapterOf(ModelChannel channel) {
        String provider = channel == null ? "" : String.valueOf(channel.getProvider()).toUpperCase();
        ILLMClient adapter = adapters.get(provider);
        if (adapter == null) {
            throw new IllegalStateException("没有 provider=" + provider + " 的适配器，已注册：" + adapters.keySet());
        }
        return adapter;
    }

    private long ms(long from, long to) {
        long v = (to - from) / 1_000_000L;
        return v <= 0 ? 1L : v;
    }
}
