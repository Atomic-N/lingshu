package com.lingshu.domain.workflow.node;

import com.lingshu.domain.model.ExecutionContext;
import com.lingshu.domain.model.NodeResult;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 叶子节点：把变量渲染进提示词模板。 */
public class PromptTemplateNode extends AbstractWorkflowNode {

    private static final Pattern VAR = Pattern.compile("\\$\\(([A-Za-z0-9_]+)\\)");

    public PromptTemplateNode(String nodeId, String nodeName, Map<String, String> config) {
        super(nodeId, "PROMPT", nodeName, config);
    }

    @Override
    protected NodeResult doExecute(ExecutionContext ctx) {
        String template = config.getOrDefault("template", "$(input)");
        String rendered = render(template, ctx);
        ctx.getVariables().put(nodeId, rendered);
        NodeResult result = new NodeResult();
        result.setStatus("SUCCESS");
        result.setOutput(rendered);
        ctx.trace("组合", "PromptTemplateNode.doExecute()", "模板渲染 -> " + rendered);
        return result;
    }

    private String render(String template, ExecutionContext ctx) {
        Matcher m = VAR.matcher(template);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String key = m.group(1);
            String value;
            if ("input".equals(key)) {
                value = lastOutput(ctx);
            } else if (ctx.getVariables().containsKey(key)) {
                value = String.valueOf(ctx.getVariables().get(key));
            } else {
                value = "";
            }
            m.appendReplacement(sb, Matcher.quoteReplacement(value));
        }
        m.appendTail(sb);
        return sb.toString();
    }
}
