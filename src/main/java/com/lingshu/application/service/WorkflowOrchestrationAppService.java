package com.lingshu.application.service;

import com.lingshu.domain.model.WorkflowDefinition;
import com.lingshu.domain.port.IWorkflowRepository;
import com.lingshu.domain.workflow.builder.WorkflowBuilder;
import com.lingshu.domain.workflow.builder.WorkflowCaretaker;
import com.lingshu.domain.workflow.builder.WorkflowMemento;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;

/** 编排侧应用服务：校验（拓扑排序）、存版本、回滚。 */
@Service
public class WorkflowOrchestrationAppService {

    private final IWorkflowRepository workflowRepository;
    private final WorkflowCaretaker caretaker = new WorkflowCaretaker();

    public WorkflowOrchestrationAppService(IWorkflowRepository workflowRepository) {
        this.workflowRepository = workflowRepository;
    }

    /** 有环抛 IllegalStateException（带环路径），无环则落库并压入备忘录。 */
    public WorkflowDefinition validateAndSave(WorkflowDefinition raw) {
        WorkflowBuilder builder = new WorkflowBuilder(raw.getWorkflowKey())
                .name(raw.getName())
                .dagJson(raw.getDagJson());
        raw.getNodeConfigs().forEach((id, cfg) ->
                builder.addNode(id, cfg.get("type"), cfg.get("name"), cfg));
        raw.getEdges().forEach(e -> builder.addEdge(e.getFromNodeId(), e.getToNodeId(), e.getCondition()));

        int version = workflowRepository.maxVersion(raw.getWorkflowKey()) + 1;
        builder.version(version);
        WorkflowDefinition definition = builder.build();

        Long id = workflowRepository.saveDefinition(definition);
        definition.setId(id);
        definition.setStatus("PUBLISHED");

        WorkflowMemento memento = new WorkflowMemento(definition.getWorkflowKey(), version,
                definition.getDagJson(), definition.getEdges());
        caretaker.push(memento);
        return definition;
    }

    /** 回滚到上一版本快照，写出一条 version+1 的新定义，返回新旧版本号。 */
    public Map<String, Object> rollback(String workflowKey) {
        Optional<WorkflowMemento> previous = caretaker.previous();
        if (previous.isEmpty()) {
            throw new IllegalStateException("没有可回滚的历史版本：" + workflowKey);
        }
        WorkflowMemento memento = previous.get();
        int newVersion = workflowRepository.maxVersion(workflowKey) + 1;

        WorkflowBuilder builder = new WorkflowBuilder(workflowKey)
                .name("回滚自 v" + memento.getVersion())
                .version(newVersion)
                .dagJson(memento.getDagJson());
        WorkflowDefinition parsed = workflowRepository.findLatestByKey(workflowKey);
        if (parsed != null && parsed.getNodeConfigs() != null && !parsed.getNodeConfigs().isEmpty()) {
            parsed.getNodeConfigs().forEach((id, cfg) ->
                    builder.addNode(id, cfg.get("type"), cfg.get("name"), cfg));
            parsed.getEdges().forEach(e -> builder.addEdge(e.getFromNodeId(), e.getToNodeId(), e.getCondition()));
        }
        WorkflowDefinition definition = builder.build();
        definition.setDagJson(memento.getDagJson());
        Long id = workflowRepository.saveDefinition(definition);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("workflowKey", workflowKey);
        result.put("oldVersion", memento.getVersion());
        result.put("newVersion", newVersion);
        result.put("definitionId", id);
        return result;
    }

    public WorkflowCaretaker caretaker() {
        return caretaker;
    }
}
