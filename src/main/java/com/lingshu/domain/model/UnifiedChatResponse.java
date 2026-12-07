package com.lingshu.domain.model;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import lombok.Data;

/** 统一出参：正文、命中渠道、账单与两处耗时。 */
@Data
public class UnifiedChatResponse {

    private String content;
    private String provider;
    private String channelName;
    private String modelName;
    private int promptTokens;
    private int completionTokens;
    private BigDecimal cost = BigDecimal.ZERO;
    private long gatewayCostMs;
    private long fallbackCostMs;
    private String traceId;
    private List<String> patternTraceLogs = new ArrayList<>();
}
