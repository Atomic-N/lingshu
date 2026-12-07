package com.lingshu.domain.workflow.node;

import com.lingshu.domain.model.ExecutionContext;
import com.lingshu.domain.model.NodeResult;
import java.util.LinkedHashMap;
import java.util.Map;

/** 组合模式的抽象构件：模板方法定义 校验 -> 执行 -> 记录 的骨架。 */
public abstract class AbstractWorkflowNode {

    protected String nodeId;
    protected String nodeType;
    protected String nodeName;
    protected Map<String, String> config = new LinkedHashMap<>();

    protected AbstractWorkflowNode(String nodeId, String nodeType, String nodeName, Map<String, String> config) {
        this.nodeId = nodeId;
        this.nodeType = nodeType;
        this.nodeName = nodeName;
        if (config != null) {
            this.config = new LinkedHashMap<>(config);
        }
    }

    public String getNodeId() {
        return nodeId;
    }

    public String getNodeType() {
        return nodeType;
    }

    public String getNodeName() {
        return nodeName;
    }

    public Map<String, String> getConfig() {
        return config;
    }

    public final NodeResult execute(ExecutionContext ctx) {
        NodeResult result;
        try {
            ctx.trace("组合", getClass().getSimpleName() + ".execute()", "进入节点 " + nodeId);
            result = doExecute(ctx);
            if (result.getStatus() == null) {
                result.setStatus("SUCCESS");
            }
        } catch (RuntimeException ex) {
            result = new NodeResult();
            result.setStatus("FAILED");
            result.setErrorMsg(ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage());
            result.setOutput("");
        }
        result.setNodeId(nodeId);
        result.setNodeType(nodeType);
        result.setNodeName(nodeName);
        ctx.getResults().add(result);
        return result;
    }

    protected abstract NodeResult doExecute(ExecutionContext ctx);

    protected String lastOutput(ExecutionContext ctx) {
        if (ctx.getResults().isEmpty()) {
            return ctx.getInput();
        }
        return ctx.getResults().get(ctx.getResults().size() - 1).getOutput();
    }
}
