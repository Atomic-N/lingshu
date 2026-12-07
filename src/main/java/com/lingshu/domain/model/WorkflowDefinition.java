package com.lingshu.domain.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.Data;

/** 工作流定义：版本化的 DAG。 */
@Data
public class WorkflowDefinition {

    private Long id;
    private String workflowKey;
    private String name;
    private int version = 1;
    private String status = "PUBLISHED";
    private String dagJson;

    /** 节点顺序（拓扑序）。 */
    private List<String> nodeIds = new ArrayList<>();

    /** 节点配置：nodeId -> {type,name,template,expression,tool,strategy}。 */
    private Map<String, Map<String, String>> nodeConfigs = new LinkedHashMap<>();

    private List<WorkflowEdge> edges = new ArrayList<>();
}
