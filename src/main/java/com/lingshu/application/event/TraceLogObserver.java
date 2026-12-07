package com.lingshu.application.event;

import com.lingshu.domain.model.NodeResult;
import com.lingshu.domain.port.INodeLogRepository;
import org.springframework.stereotype.Component;

/** 观察者 2：把节点轨迹与两处耗时写 node_execution_logs。 */
@Component
public class TraceLogObserver implements IExecutionObserver {

    private final INodeLogRepository nodeLogRepository;

    public TraceLogObserver(INodeLogRepository nodeLogRepository) {
        this.nodeLogRepository = nodeLogRepository;
    }

    @Override
    public void onEvent(WorkflowEvent event) {
        NodeResult result = new NodeResult();
        result.setNodeId(event.getNodeId());
        result.setNodeType(event.getNodeType());
        result.setStatus(event.getStatus());
        result.setPromptTokens(event.getPromptTokens());
        result.setCompletionTokens(event.getCompletionTokens());
        result.setCost(event.getCost());
        result.setGatewayCostMs(event.getGatewayCostMs());
        result.setFallbackCostMs(event.getFallbackCostMs());
        result.setTrace(event.getTrace());
        nodeLogRepository.append(event.getInstanceId(), result);
    }
}
