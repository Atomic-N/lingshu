package com.lingshu.infrastructure.adapter;

import com.lingshu.domain.port.ILLMClient;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

/** 工厂：按 provider 取适配器，消除散落 switch。 */
@Component
public class LLMAdapterFactory {

    private final Map<String, ILLMClient> adapters = new LinkedHashMap<>();

    public LLMAdapterFactory(@Qualifier("OPENAI") ILLMClient openai,
                             @Qualifier("DEEPSEEK") ILLMClient deepseek,
                             @Qualifier("OLLAMA") ILLMClient ollama) {
        adapters.put("OPENAI", openai);
        adapters.put("DEEPSEEK", deepseek);
        adapters.put("OLLAMA", ollama);
    }

    public ILLMClient of(String provider) {
        ILLMClient client = adapters.get(provider == null ? "" : provider.toUpperCase());
        if (client == null) {
            throw new IllegalStateException("未知 provider：" + provider);
        }
        return client;
    }

    public Map<String, ILLMClient> adapters() {
        return adapters;
    }
}
