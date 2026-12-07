package com.lingshu.domain.workflow.node;

import com.lingshu.domain.model.ExecutionContext;
import com.lingshu.domain.model.NodeResult;
import java.util.Map;

/** 叶子节点：按关键字判定分支走向。 */
public class ConditionBranchNode extends AbstractWorkflowNode {

    public ConditionBranchNode(String nodeId, String nodeName, Map<String, String> config) {
        super(nodeId, "CONDITION", nodeName, config);
    }

    @Override
    protected NodeResult doExecute(ExecutionContext ctx) {
        String keyword = config.getOrDefault("keyword", "");
        String input = lastOutput(ctx);
        boolean matched = keyword.isEmpty() || (input != null && input.contains(keyword));
        ctx.getVariables().put("branch", matched ? "TRUE" : "FALSE");
        NodeResult result = new NodeResult();
        result.setStatus("SUCCESS");
        result.setOutput(matched ? "TRUE" : "FALSE");
        ctx.trace("组合", "ConditionBranchNode.doExecute()", "关键字[" + keyword + "] 判定 -> " + result.getOutput());
        return result;
    }
}
