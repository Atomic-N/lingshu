package com.lingshu.domain.model;

import java.math.BigDecimal;
import lombok.Data;

/** 单节点执行结果。 */
@Data
public class NodeResult {

    private String nodeId;
    private String nodeType;
    private String nodeName;
    private String status = "SUCCESS";
    private String output = "";
    private int promptTokens;
    private int completionTokens;
    private BigDecimal cost = BigDecimal.ZERO;
    private long gatewayCostMs;
    private long fallbackCostMs;
    private String trace = "";
    private String errorMsg = "";
}
