package com.lingshu.domain.workflow.node;

import com.lingshu.domain.model.ExecutionContext;
import com.lingshu.domain.model.NodeResult;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 组合模式的容器：按边序号串行递归执行子节点。 */
public class CompositeNodeGroup extends AbstractWorkflowNode {

    private final List<AbstractWorkflowNode> children = new ArrayList<>();

    public CompositeNodeGroup(String nodeId, String nodeName, Map<String, String> config) {
        super(nodeId, "GROUP", nodeName, config);
    }

    public void add(AbstractWorkflowNode child) {
        children.add(child);
    }

    public List<AbstractWorkflowNode> getChildren() {
        return children;
    }

    @Override
    protected NodeResult doExecute(ExecutionContext ctx) {
        StringBuilder sb = new StringBuilder();
        for (AbstractWorkflowNode child : children) {
            NodeResult r = child.execute(ctx);
            sb.append('[').append(child.getNodeId()).append(':').append(r.getStatus()).append("] ");
            if ("FAILED".equals(r.getStatus())) {
                NodeResult failed = new NodeResult();
                failed.setStatus("FAILED");
                failed.setOutput(sb.toString());
                failed.setErrorMsg("子节点 " + child.getNodeId() + " 失败：" + r.getErrorMsg());
                return failed;
            }
            sb.append(r.getOutput()).append(' ');
        }
        NodeResult result = new NodeResult();
        result.setStatus("SUCCESS");
        result.setOutput(sb.toString().trim());
        return result;
    }
}
