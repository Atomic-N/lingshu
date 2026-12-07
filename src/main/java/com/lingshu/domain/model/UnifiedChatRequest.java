package com.lingshu.domain.model;

import java.util.ArrayList;
import java.util.List;
import lombok.Data;

/** 网关统一入参：令牌、工作流、策略与用户输入。 */
@Data
public class UnifiedChatRequest {

    /** 网关访问令牌（对应 sys_users.api_token）。 */
    private String apiToken;

    private String workflowKey;

    /** 路由策略：COST_FIRST / LOW_LATENCY / ROUND_ROBIN。 */
    private String strategyType;

    /** 用户输入文本。 */
    private String input;

    private List<String> messages = new ArrayList<>();

    public String effectiveInput() {
        if (input != null && !input.isBlank()) {
            return input;
        }
        if (messages != null && !messages.isEmpty()) {
            return messages.get(messages.size() - 1);
        }
        return "";
    }
}
