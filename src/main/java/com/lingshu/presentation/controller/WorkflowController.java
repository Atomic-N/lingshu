package com.lingshu.presentation.controller;

import com.lingshu.application.filter.AbstractRequestHandler;
import com.lingshu.application.service.WorkflowExecutionAppService;
import com.lingshu.application.service.WorkflowOrchestrationAppService;
import com.lingshu.domain.model.ExecutionContext;
import com.lingshu.domain.model.NodeResult;
import com.lingshu.domain.model.UnifiedChatRequest;
import com.lingshu.domain.model.WorkflowDefinition;
import com.lingshu.domain.model.WorkflowInstance;
import com.lingshu.domain.port.INodeLogRepository;
import com.lingshu.domain.port.IWorkflowRepository;
import com.lingshu.infrastructure.converter.WorkflowDefinitionConverter;
import com.lingshu.infrastructure.converter.WorkflowDefinitionDto;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 工作流 REST 入口：校验、回滚、执行、实例查询。 */
@RestController
@RequestMapping("/api/workflow")
public class WorkflowController {

    private final WorkflowOrchestrationAppService orchestrationAppService;
    private final WorkflowExecutionAppService executionAppService;
    private final WorkflowDefinitionConverter converter;
    private final AbstractRequestHandler requestChain;
    private final IWorkflowRepository workflowRepository;
    private final INodeLogRepository nodeLogRepository;

    public WorkflowController(WorkflowOrchestrationAppService orchestrationAppService,
                              WorkflowExecutionAppService executionAppService,
                              WorkflowDefinitionConverter converter,
                              AbstractRequestHandler requestChain,
                              IWorkflowRepository workflowRepository,
                              INodeLogRepository nodeLogRepository) {
        this.orchestrationAppService = orchestrationAppService;
        this.executionAppService = executionAppService;
        this.converter = converter;
        this.requestChain = requestChain;
        this.workflowRepository = workflowRepository;
        this.nodeLogRepository = nodeLogRepository;
    }

    /** 真实拓扑排序：有环返回 400 + 环路径，无环存库并写一份备忘录。 */
    @PostMapping("/validate")
    public Map<String, Object> validate(@RequestBody String dagJson) {
        WorkflowDefinitionDto dto = converter.parse(dagJson);
        WorkflowDefinition raw = converter.toDefinition(dto);
        raw.setDagJson(dagJson);
        WorkflowDefinition saved = orchestrationAppService.validateAndSave(raw);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("definitionId", saved.getId());
        result.put("workflowKey", saved.getWorkflowKey());
        result.put("version", saved.getVersion());
        result.put("nodeCount", saved.getNodeIds().size());
        result.put("topologicalOrder", saved.getNodeIds());
        return result;
    }

    /** 回滚到上一版本快照。 */
    @PostMapping("/rollback")
    public Map<String, Object> rollback(@RequestBody Map<String, String> body) {
        String workflowKey = body.getOrDefault("workflowKey", "demo-flow");
        return orchestrationAppService.rollback(workflowKey);
    }

    /** 执行：责任链 -> 状态迁移 -> 节点执行 -> 事件分发。 */
    @PostMapping("/execute")
    public Map<String, Object> execute(@RequestHeader(value = "Authorization", required = false) String authorization,
                                       @RequestBody Map<String, Object> body) {
        Long definitionId = Long.valueOf(String.valueOf(body.get("definitionId")));
        String strategyType = String.valueOf(body.getOrDefault("strategyType", "COST_FIRST"));
        String input = String.valueOf(body.getOrDefault("input", ""));

        UnifiedChatRequest request = new UnifiedChatRequest();
        request.setApiToken(bearer(authorization));
        request.setStrategyType(strategyType);
        request.setInput(input);

        ExecutionContext ctx = new ExecutionContext();
        ctx.setRequestId(UUID.randomUUID().toString());
        ctx.trace("责任链", "WorkflowController.execute()", "请求进入，definitionId=" + definitionId);
        requestChain.handle(request, ctx);

        return executionAppService.execute(definitionId, strategyType, input, ctx);
    }

    /** 实例列表（含状态、耗时、账单）与节点日志。 */
    @GetMapping("/instances")
    public List<Map<String, Object>> instances() {
        List<Map<String, Object>> result = new ArrayList<>();
        for (WorkflowInstance instance : workflowRepository.listInstances()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("instanceId", instance.getId());
            row.put("workflowKey", instance.getWorkflowKey());
            row.put("status", instance.getStatus());
            row.put("currentNode", instance.getCurrentNode());
            row.put("errorMsg", instance.getErrorMsg());
            row.put("startedAt", instance.getStartedAt());
            row.put("finishedAt", instance.getFinishedAt());
            row.put("durationMs", durationMs(instance.getStartedAt(), instance.getFinishedAt()));
            List<NodeResult> logs = nodeLogRepository.listByInstance(instance.getId());
            long prompt = 0;
            long completion = 0;
            java.math.BigDecimal cost = java.math.BigDecimal.ZERO;
            long gateway = 0;
            long fallback = 0;
            for (NodeResult r : logs) {
                prompt += r.getPromptTokens();
                completion += r.getCompletionTokens();
                cost = cost.add(r.getCost() == null ? java.math.BigDecimal.ZERO : r.getCost());
                gateway = Math.max(gateway, r.getGatewayCostMs());
                fallback = Math.max(fallback, r.getFallbackCostMs());
            }
            Map<String, Object> bill = new LinkedHashMap<>();
            bill.put("promptTokens", prompt);
            bill.put("completionTokens", completion);
            bill.put("cost", cost);
            bill.put("maxGatewayCostMs", gateway);
            bill.put("maxFallbackCostMs", fallback);
            row.put("bill", bill);
            row.put("nodeLogs", logs);
            result.add(row);
        }
        return result;
    }

    private long durationMs(LocalDateTime start, LocalDateTime end) {
        if (start == null) {
            return 0L;
        }
        LocalDateTime finish = end == null ? LocalDateTime.now() : end;
        return Math.max(0L, Duration.between(start, finish).toMillis());
    }

    private String bearer(String authorization) {
        if (authorization == null) {
            return "";
        }
        String value = authorization.trim();
        if (value.toLowerCase().startsWith("bearer ")) {
            return value.substring(7).trim();
        }
        return value;
    }
}
