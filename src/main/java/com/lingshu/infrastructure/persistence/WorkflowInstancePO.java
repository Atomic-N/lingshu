package com.lingshu.infrastructure.persistence;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

/** workflow_instances 持久化对象。 */
@Data
@TableName("workflow_instances")
public class WorkflowInstancePO {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long definitionId;
    private String workflowKey;
    private String status;
    private String currentNode;
    private String errorMsg;
    private LocalDateTime startedAt;
    private LocalDateTime finishedAt;
    private LocalDateTime createdAt;
}
