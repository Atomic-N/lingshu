package com.lingshu.domain.port;

import com.lingshu.domain.model.ExecutionContext;
import com.lingshu.domain.model.ModelChannel;
import com.lingshu.domain.model.UnifiedChatRequest;
import com.lingshu.domain.model.UnifiedChatResponse;
import java.util.List;

/** 厂商无关的模型调用端口。 */
public interface ILLMClient {

    /** 单渠道调用。 */
    UnifiedChatResponse chat(UnifiedChatRequest request, ModelChannel channel);

    /**
     * 按候选链调用：默认只取首个渠道。
     * FallbackLLMProxy 覆写此方法实现主备切换与两处计时。
     */
    default UnifiedChatResponse chatChain(UnifiedChatRequest request, List<ModelChannel> chain, ExecutionContext ctx) {
        return chat(request, chain.get(0));
    }

    /** 主渠道超时/失败信号（嵌套在此接口内，避免新增独立类型）。 */
    class LlmTimeoutException extends RuntimeException {
        public LlmTimeoutException(String message) {
            super(message);
        }
    }
}
