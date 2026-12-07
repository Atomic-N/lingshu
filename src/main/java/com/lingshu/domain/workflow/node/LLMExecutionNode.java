package com.lingshu.domain.workflow.node;

import com.lingshu.domain.model.ExecutionContext;
import com.lingshu.domain.model.ModelChannel;
import com.lingshu.domain.model.NodeResult;
import com.lingshu.domain.model.UnifiedChatRequest;
import com.lingshu.domain.model.UnifiedChatResponse;
import com.lingshu.domain.port.ILLMClient;
import java.util.List;
import java.util.Map;

/** 叶子节点：经 ILLMClient 端口完成一次模型调用。 */
public class LLMExecutionNode extends AbstractWorkflowNode {

    private final ILLMClient llmClient;

    public LLMExecutionNode(String nodeId, String nodeName, Map<String, String> config, ILLMClient llmClient) {
        super(nodeId, "LLM", nodeName, config);
        this.llmClient = llmClient;
    }

    @Override
    protected NodeResult doExecute(ExecutionContext ctx) {
        List<ModelChannel> chain = ctx.getCandidateChannels();
        if (chain == null || chain.isEmpty()) {
            throw new IllegalStateException("没有可用渠道，无法执行 LLM 节点");
        }
        UnifiedChatRequest req = new UnifiedChatRequest();
        req.setWorkflowKey(ctx.getWorkflowKey());
        req.setApiToken("");
        req.setStrategyType(config.getOrDefault("strategy", "COST_FIRST"));
        req.setInput(lastOutput(ctx));

        UnifiedChatResponse resp = llmClient.chatChain(req, chain, ctx);
        ModelChannel hit = chain.get(0);
        for (ModelChannel candidate : chain) {
            if (candidate.getProvider() != null && candidate.getProvider().equalsIgnoreCase(resp.getProvider())) {
                hit = candidate;
                break;
            }
        }
        ctx.setHitChannel(hit);
        ctx.getVariables().put(nodeId + ".content", resp.getContent());

        NodeResult result = new NodeResult();
        result.setStatus("SUCCESS");
        result.setOutput(resp.getContent());
        result.setPromptTokens(resp.getPromptTokens());
        result.setCompletionTokens(resp.getCompletionTokens());
        result.setCost(resp.getCost());
        result.setGatewayCostMs(resp.getGatewayCostMs());
        result.setFallbackCostMs(resp.getFallbackCostMs());
        ctx.trace("组合", "LLMExecutionNode.doExecute()",
                "调用 provider=" + resp.getProvider() + "，token=" + resp.getPromptTokens() + "/" + resp.getCompletionTokens());
        return result;
    }
}
