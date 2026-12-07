package com.lingshu.domain.workflow.builder;

import com.lingshu.domain.model.WorkflowEdge;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;

/** 备忘录：某个版本的 DAG 快照。 */
@Getter
public class WorkflowMemento {

    private final String workflowKey;
    private final int version;
    private final String dagJson;
    private final List<WorkflowEdge> edges;
    private final LocalDateTime createdAt;

    public WorkflowMemento(String workflowKey, int version, String dagJson, List<WorkflowEdge> edges) {
        this.workflowKey = workflowKey;
        this.version = version;
        this.dagJson = dagJson;
        this.edges = edges == null ? new ArrayList<>() : new ArrayList<>(edges);
        this.createdAt = LocalDateTime.now();
    }
}
