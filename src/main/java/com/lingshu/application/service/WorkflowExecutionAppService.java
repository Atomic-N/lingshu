package com.lingshu.application.service;

import com.lingshu.domain.model.ExecutionContext;
import com.lingshu.domain.model.ModelChannel;
import com.lingshu.domain.model.NodeResult;
import com.lingshu.domain.model.UnifiedChatRequest;
import com.lingshu.domain.model.WorkflowDefinition;
import com.lingshu.domain.model.WorkflowInstance;
import com.lingshu.domain.port.IChannelRepository;
import com.lingshu.domain.port.IWorkflowRepository;
import com.lingshu.domain.routing.strategy.ModelRoutingEngine;
import com.lingshu.domain.workflow.node.AbstractWorkflowNode;
import com.lingshu.domain.workflow.node.CompositeNodeGroup;
import com.lingshu.domain.workflow.node.WorkflowNodeFactory;
import com.lingshu.domain.workflow.state.IWorkflowState;
import com.lingshu.domain.workflow.state.WorkflowStateFactory;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.lingshu.domain.port.IToolPlugin;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

/** 执行侧应用服务：开实例、状态迁移落库、串行跑节点、同步分发事件。 */
@Service
public class WorkflowExecutionAppService {

    private final IWorkflowRepository workflowRepository;
    private final IChannelRepository channelRepository;
    private final WorkflowNodeFactory nodeFactory;
    private final com.lingshu.application.event.ExecutionEventBus eventBus;
    private final com.lingshu.application.event.TokenBillingObserver billingObserver;
    private final ModelRoutingEngine routingEngine = new ModelRoutingEngine();

    public WorkflowExecutionAppService(IWorkflowRepository workflowRepository,
                                       IChannelRepository channelRepository,
                                       @Qualifier("fallbackLLMProxy") com.lingshu.domain.port.ILLMClient llmClient,
                                       IToolPlugin toolPlugin,
                                       com.lingshu.application.event.ExecutionEventBus eventBus,
                                       com.lingshu.application.event.TokenBillingObserver billingObserver) {
        this.workflowRepository = workflowRepository;
        this.channelRepository = channelRepository;
        this.nodeFactory = new WorkflowNodeFactory(llmClient, toolPlugin);
        this.eventBus = eventBus;
        this.billingObserver = billingObserver;
    }

    public Map<String, Object> execute(Long definitionId, String strategyType, String input, ExecutionContext ctx) {
        WorkflowDefinition definition = workflowRepository.findDefinition(definitionId);
        ctx.setWorkflowKey(definition.getWorkflowKey());
        ctx.setInput(input);

        WorkflowInstance instance = new WorkflowInstance();
        instance.setDefinitionId(definitionId);
        instance.setWorkflowKey(definition.getWorkflowKey());
        instance.setStatus("DRAFT");
        instance.setContext(ctx);
        Long instanceId = workflowRepository.createInstance(instance);
        instance.setId(instanceId);

        try {
            transit(instance, "SUBMIT", "RUNNING", "", "");
            List<ModelChannel> channels = channelRepository.listEnabled();
            UnifiedChatRequest routeRequest = new UnifiedChatRequest();
            routeRequest.setStrategyType(strategyType);
            routeRequest.setInput(input);
            List<ModelChannel> chain = routingEngine.route(routeRequest, channels, ctx);
            ctx.setCandidateChannels(chain);

            CompositeNodeGroup root = new CompositeNodeGroup("root", "根节点组", Map.of());
            for (String nodeId : definition.getNodeIds()) {
                Map<String, String> cfg = definition.getNodeConfigs().get(nodeId);
                AbstractWorkflowNode node = nodeFactory.create(cfg.get("type"), nodeId, cfg.get("name"), cfg);
                root.add(node);
            }
            NodeResult overall = root.execute(ctx);

            for (NodeResult r : ctx.getResults()) {
                workflowRepository.updateStatus(instanceId, "RUNNING", "RUNNING", r.getNodeId(), "");
                eventBus.publish(com.lingshu.application.event.WorkflowEvent.of(instanceId, r));
            }

            if ("FAILED".equals(overall.getStatus())) {
                transit(instance, "FAIL", "FAILED", overall.getNodeId(), overall.getErrorMsg());
            } else {
                transit(instance, "COMPLETE", "COMPLETED", overall.getNodeId(), "");
            }

            Map<String, Object> response = new LinkedHashMap<>();
            response.put("instanceId", instanceId);
            response.put("finalText", overall.getOutput());
            response.put("status", instance.getStatus());
            ModelChannel hit = ctx.getHitChannel();
            response.put("channel", hit == null ? "N/A" : hit.getChannelName() + "(" + hit.getProvider() + ")");
            Map<String, Object> bill = new LinkedHashMap<>();
            bill.put("promptTokens", billingObserver.promptTokens(instanceId));
            bill.put("completionTokens", billingObserver.completionTokens(instanceId));
            bill.put("cost", billingObserver.totalCost(instanceId));
            response.put("bill", bill);
            response.put("patternTraceLogs", ctx.getPatternTraceLogs());
            response.put("nodes", ctx.getResults());
            return response;
        } catch (RuntimeException ex) {
            transit(instance, "FAIL", "FAILED", instance.getCurrentNode(), ex.getMessage());
            throw ex;
        }
    }

    private void transit(WorkflowInstance instance, String event, String target, String currentNode, String errorMsg) {
        IWorkflowState state = WorkflowStateFactory.of(instance.getStatus());
        if (!state.canTransit(event)) {
            throw new IllegalStateException("非法迁移：" + instance.getStatus() + " 不接受事件 " + event);
        }
        int rows = workflowRepository.updateStatus(instance.getId(), instance.getStatus(), target, currentNode, errorMsg);
        if (rows == 0) {
            throw new IllegalStateException("状态迁移冲突：实例 " + instance.getId() + " 当前状态已被改动");
        }
        state.onExit(instance);
        instance.setStatus(target);
        IWorkflowState next = WorkflowStateFactory.of(target);
        next.onEnter(instance);
        if (instance.getContext() != null) {
            instance.getContext().trace("状态", "WorkflowExecutionAppService.transit()",
                    event + "：" + state.name() + " -> " + target);
        }
    }
}
