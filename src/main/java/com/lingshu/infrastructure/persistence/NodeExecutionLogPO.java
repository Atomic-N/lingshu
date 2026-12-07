package com.lingshu.infrastructure.persistence;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Data;

/** node_execution_logs 持久化对象。 */
@Data
@TableName("node_execution_logs")
public class NodeExecutionLogPO {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long instanceId;
    private String nodeId;
    private String nodeType;
    private Integer promptTokens;
    private Integer completionTokens;
    private BigDecimal cost;
    private Long gatewayCostMs;
    private Long fallbackCostMs;
    private String trace;
    private LocalDateTime createdAt;
}
