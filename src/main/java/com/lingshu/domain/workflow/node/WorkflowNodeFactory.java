package com.lingshu.domain.workflow.node;

import com.lingshu.domain.port.ILLMClient;
import com.lingshu.domain.port.IToolPlugin;
import java.util.Map;

/** 工厂：按 nodeType 造节点，消除散落 switch。 */
public class WorkflowNodeFactory {

    private final ILLMClient llmClient;
    private final IToolPlugin toolPlugin;

    public WorkflowNodeFactory(ILLMClient llmClient, IToolPlugin toolPlugin) {
        this.llmClient = llmClient;
        this.toolPlugin = toolPlugin;
    }

    public AbstractWorkflowNode create(String nodeType, String nodeId, String nodeName, Map<String, String> config) {
        return switch (nodeType == null ? "" : nodeType.toUpperCase()) {
            case "PROMPT" -> new PromptTemplateNode(nodeId, nodeName, config);
            case "LLM" -> new LLMExecutionNode(nodeId, nodeName, config, llmClient);
            case "TOOL" -> new ToolInvocationNode(nodeId, nodeName, config, toolPlugin);
            case "CONDITION" -> new ConditionBranchNode(nodeId, nodeName, config);
            case "GROUP" -> new CompositeNodeGroup(nodeId, nodeName, config);
            default -> throw new IllegalStateException("未知节点类型：" + nodeType);
        };
    }
}
