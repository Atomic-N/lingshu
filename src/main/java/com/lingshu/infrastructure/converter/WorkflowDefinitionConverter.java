package com.lingshu.infrastructure.converter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lingshu.domain.model.WorkflowDefinition;
import com.lingshu.domain.model.WorkflowEdge;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** JSON <-> 领域对象 的唯一转换点。 */
@Component
public class WorkflowDefinitionConverter {

    private final ObjectMapper objectMapper;

    public WorkflowDefinitionConverter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public WorkflowDefinitionDto parse(String json) {
        try {
            WorkflowDefinitionDto dto = objectMapper.readValue(json, WorkflowDefinitionDto.class);
            if (dto.getNodes() == null || dto.getNodes().isEmpty()) {
                throw new IllegalStateException("DAG 里没有节点");
            }
            return dto;
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("DAG JSON 解析失败：" + ex.getMessage());
        }
    }

    public WorkflowDefinition toDefinition(WorkflowDefinitionDto dto) {
        WorkflowDefinition definition = new WorkflowDefinition();
        definition.setWorkflowKey(dto.getWorkflowKey());
        definition.setName(dto.getName() == null ? "未命名工作流" : dto.getName());
        Map<String, Map<String, String>> configs = new LinkedHashMap<>();
        List<String> ids = new ArrayList<>();
        for (WorkflowDefinitionDto.NodeDto node : dto.getNodes()) {
            Map<String, String> cfg = new LinkedHashMap<>(node.getConfig() == null ? Map.of() : node.getConfig());
            cfg.put("type", node.getType());
            cfg.put("name", node.getName() == null ? node.getId() : node.getName());
            configs.put(node.getId(), cfg);
            ids.add(node.getId());
        }
        List<WorkflowEdge> edges = new ArrayList<>();
        int seq = 0;
        for (WorkflowDefinitionDto.EdgeDto edge : dto.getEdges()) {
            edges.add(new WorkflowEdge(edge.getFrom(), edge.getTo(), edge.getCondition(), seq++));
        }
        definition.setNodeConfigs(configs);
        definition.setNodeIds(ids);
        definition.setEdges(edges);
        return definition;
    }

    /** 从库里读出来的 DAG JSON 还原成领域对象。 */
    public WorkflowDefinition toDefinition(Long id, String json, Integer version, String status, String name, String workflowKey) {
        WorkflowDefinitionDto dto = parse(json);
        WorkflowDefinition definition = toDefinition(dto);
        definition.setId(id);
        definition.setVersion(version == null ? 1 : version);
        definition.setStatus(status);
        definition.setDagJson(json);
        if (definition.getWorkflowKey() == null) {
            definition.setWorkflowKey(workflowKey);
        }
        if (name != null) {
            definition.setName(name);
        }
        return definition;
    }

    public String toJson(WorkflowDefinition definition) {
        WorkflowDefinitionDto dto = new WorkflowDefinitionDto();
        dto.setWorkflowKey(definition.getWorkflowKey());
        dto.setName(definition.getName());
        List<WorkflowDefinitionDto.NodeDto> nodes = new ArrayList<>();
        definition.getNodeConfigs().forEach((id, cfg) -> {
            WorkflowDefinitionDto.NodeDto node = new WorkflowDefinitionDto.NodeDto();
            node.setId(id);
            node.setType(cfg.get("type"));
            node.setName(cfg.get("name"));
            Map<String, String> copy = new LinkedHashMap<>(cfg);
            copy.remove("type");
            copy.remove("name");
            node.setConfig(copy);
            nodes.add(node);
        });
        dto.setNodes(nodes);
        List<WorkflowDefinitionDto.EdgeDto> edges = new ArrayList<>();
        for (WorkflowEdge edge : definition.getEdges()) {
            WorkflowDefinitionDto.EdgeDto e = new WorkflowDefinitionDto.EdgeDto();
            e.setFrom(edge.getFromNodeId());
            e.setTo(edge.getToNodeId());
            e.setCondition(edge.getCondition());
            edges.add(e);
        }
        dto.setEdges(edges);
        try {
            return objectMapper.writeValueAsString(dto);
        } catch (Exception ex) {
            throw new IllegalStateException("DAG 序列化失败：" + ex.getMessage());
        }
    }
}
