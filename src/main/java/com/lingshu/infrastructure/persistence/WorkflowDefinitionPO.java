package com.lingshu.infrastructure.persistence;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

/** workflow_definitions 持久化对象。 */
@Data
@TableName("workflow_definitions")
public class WorkflowDefinitionPO {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String workflowKey;
    private String name;
    private Integer version;
    private String dagJson;
    private String status;
    private Long authorId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
