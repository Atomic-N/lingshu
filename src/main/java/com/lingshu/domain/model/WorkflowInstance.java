package com.lingshu.domain.model;

import java.time.LocalDateTime;
import lombok.Data;

/** 工作流实例：状态、当前节点与起止时间，全部与 workflow_instances 对齐。 */
@Data
public class WorkflowInstance {

    private Long id;
    private Long definitionId;
    private String workflowKey;
    private String status = "DRAFT";
    private String currentNode = "";
    private String errorMsg = "";
    private LocalDateTime startedAt;
    private LocalDateTime finishedAt;
    private ExecutionContext context;
}
