package com.lingshu.application.event;

import com.lingshu.domain.model.NodeResult;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Data;

/** 执行事件：一个节点跑完就发一条。 */
@Data
public class WorkflowEvent {

    private Long instanceId;
    private String nodeId;
    private String nodeType;
    private String status;
    private int promptTokens;
    private int completionTokens;
    private BigDecimal cost = BigDecimal.ZERO;
    private long gatewayCostMs;
    private long fallbackCostMs;
    private String trace;
    private LocalDateTime occurredAt = LocalDateTime.now();

    public static WorkflowEvent of(Long instanceId, NodeResult result) {
        WorkflowEvent event = new WorkflowEvent();
        event.setInstanceId(instanceId);
        event.setNodeId(result.getNodeId());
        event.setNodeType(result.getNodeType());
        event.setStatus(result.getStatus());
        event.setPromptTokens(result.getPromptTokens());
        event.setCompletionTokens(result.getCompletionTokens());
        event.setCost(result.getCost());
        event.setGatewayCostMs(result.getGatewayCostMs());
        event.setFallbackCostMs(result.getFallbackCostMs());
        event.setTrace(result.getTrace());
        return event;
    }
}
