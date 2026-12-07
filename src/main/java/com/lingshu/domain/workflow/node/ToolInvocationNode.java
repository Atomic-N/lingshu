package com.lingshu.domain.workflow.node;

import com.lingshu.domain.model.ExecutionContext;
import com.lingshu.domain.model.NodeResult;
import com.lingshu.domain.port.IToolPlugin;
import java.util.HashMap;
import java.util.Map;

/** 叶子节点：经 IToolPlugin 端口调用外部工具（本期为本地 MathEvalToolPlugin）。 */
public class ToolInvocationNode extends AbstractWorkflowNode {

    private final IToolPlugin plugin;

    public ToolInvocationNode(String nodeId, String nodeName, Map<String, String> config, IToolPlugin plugin) {
        super(nodeId, "TOOL", nodeName, config);
        this.plugin = plugin;
    }

    @Override
    protected NodeResult doExecute(ExecutionContext ctx) {
        Map<String, Object> args = new HashMap<>();
        args.put("expression", config.getOrDefault("expression", ""));
        args.put("input", lastOutput(ctx));
        String value = plugin.invoke(args);
        ctx.getVariables().put(nodeId + ".result", value);
        NodeResult result = new NodeResult();
        result.setStatus("SUCCESS");
        result.setOutput(value);
        ctx.trace("适配器", "ToolInvocationNode.doExecute()", "调用工具 " + plugin.toolName() + " -> " + value);
        return result;
    }
}
