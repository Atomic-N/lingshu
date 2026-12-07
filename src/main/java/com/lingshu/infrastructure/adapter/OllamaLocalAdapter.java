package com.lingshu.infrastructure.adapter;

import com.lingshu.domain.model.ExecutionContext;
import com.lingshu.domain.model.ModelChannel;
import com.lingshu.domain.model.UnifiedChatRequest;
import com.lingshu.domain.model.UnifiedChatResponse;
import com.lingshu.domain.port.ILLMClient;
import dev.langchain4j.model.openai.OpenAiChatModel;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 本地 Ollama 适配器（provider=OLLAMA）。
 *
 * <p>无真实 API Key 时走模拟模式：sleep 300ms 后返回带 provider 名的仿真文本。
 * 请求头 X-Simulate-Primary-Failure 为 true 且当前是主渠道调用时，立刻抛 LlmTimeoutException（不 sleep）。
 * RequestContextHolder 只在本层使用。
 */
@Component("OLLAMA")
public class OllamaLocalAdapter implements ILLMClient {

    private static final Logger log = LoggerFactory.getLogger(OllamaLocalAdapter.class);
    private static final String FAIL_HEADER = "X-Simulate-Primary-Failure";
    private static final long SIMULATE_SLEEP_MS = 300L;

    private final ApiKeyCipher cipher;

    public OllamaLocalAdapter(ApiKeyCipher cipher) {
        this.cipher = cipher;
    }

    @Override
    public UnifiedChatResponse chat(UnifiedChatRequest request, ModelChannel channel) {
        if (simulateFailureRequested() && ExecutionContext.isPrimaryCall()) {
            throw new ILLMClient.LlmTimeoutException("模拟主渠道超时（OLLAMA）");
        }
        String prompt = request == null ? "" : request.effectiveInput();
        String apiKey = cipher.decryptSafe(channel.getApiKeyCipher());
        String content;
        if (apiKey != null && apiKey.startsWith("sk-")) {
            content = callLangChain4j(apiKey, channel, prompt);
        } else {
            sleep(SIMULATE_SLEEP_MS);
            content = "【" + channel.getProvider() + "/" + channel.getModelName() + " 模拟响应】收到：" + prompt;
        }
        return buildResponse(channel, prompt, content);
    }

    private boolean simulateFailureRequested() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs)) {
            return false;
        }
        String v = attrs.getRequest().getHeader(FAIL_HEADER);
        return v != null && "true".equalsIgnoreCase(v.trim());
    }

    private String callLangChain4j(String apiKey, ModelChannel channel, String prompt) {
        try {
            OpenAiChatModel model = OpenAiChatModel.builder()
                    .apiKey(apiKey)
                    .baseUrl(channel.getBaseUrl())
                    .modelName(channel.getModelName())
                    .timeout(Duration.ofSeconds(30))
                    .build();
            return model.chat(prompt);
        } catch (RuntimeException ex) {
            log.warn("OLLAMA 真实调用失败，向上抛：{}", ex.getMessage());
            throw new ILLMClient.LlmTimeoutException("OLLAMA 调用失败：" + ex.getMessage());
        }
    }

    private UnifiedChatResponse buildResponse(ModelChannel channel, String prompt, String content) {
        int promptTokens = Math.max(1, prompt.length() / 2 + 5);
        int completionTokens = Math.max(1, content.length() / 2);
        BigDecimal price = channel.getCostPer1k() == null ? BigDecimal.ZERO : channel.getCostPer1k();
        BigDecimal cost = price.multiply(BigDecimal.valueOf(promptTokens + completionTokens))
                .divide(BigDecimal.valueOf(1000), 6, RoundingMode.HALF_UP);
        UnifiedChatResponse response = new UnifiedChatResponse();
        response.setContent(content);
        response.setProvider(channel.getProvider());
        response.setChannelName(channel.getChannelName());
        response.setModelName(channel.getModelName());
        response.setPromptTokens(promptTokens);
        response.setCompletionTokens(completionTokens);
        response.setCost(cost);
        return response;
    }

    private void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }
}
