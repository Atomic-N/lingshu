package com.lingshu.domain.model;

import java.math.BigDecimal;
import lombok.Data;

/** 模型渠道：一个可被路由选中的 provider 接入点。 */
@Data
public class ModelChannel {

    private Long id;
    private String channelName;
    private String provider;
    private String modelName;
    private String baseUrl;
    private String apiKeyCipher;
    private BigDecimal costPer1k = BigDecimal.ZERO;
    private int avgLatencyMs;
    private int priority = 1;
    private boolean enabled = true;
}
