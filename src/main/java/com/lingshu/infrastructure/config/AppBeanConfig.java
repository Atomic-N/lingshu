package com.lingshu.infrastructure.config;

import com.lingshu.application.filter.AbstractRequestHandler;
import com.lingshu.application.filter.AuthCheckHandler;
import com.lingshu.application.filter.RateLimitHandler;
import com.lingshu.application.filter.SensitiveWordFilterHandler;
import com.lingshu.application.proxy.FallbackLLMProxy;
import com.lingshu.domain.port.ILLMClient;
import com.lingshu.domain.port.IUserRepository;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.SpringApplication;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 只装配两样需要手写的东西：
 * 1) ILLMClient 聚合代理 FallbackLLMProxy(Map<provider, ILLMClient>)；
 * 2) 责任链头节点 AuthCheckHandler -> RateLimitHandler -> SensitiveWordFilterHandler。
 * 其余 Bean 一律用 @Component / @Service / @Repository 自动装配。
 */
@SpringBootApplication(scanBasePackages = "com.lingshu")
@MapperScan("com.lingshu.infrastructure.persistence")
public class AppBeanConfig {

    public static void main(String[] args) {
        SpringApplication.run(AppBeanConfig.class, args);
    }

    @Bean
    public ILLMClient fallbackLLMProxy(@Qualifier("OPENAI") ILLMClient openai,
                                       @Qualifier("DEEPSEEK") ILLMClient deepseek,
                                       @Qualifier("OLLAMA") ILLMClient ollama) {
        Map<String, ILLMClient> adapters = new LinkedHashMap<>();
        adapters.put("OPENAI", openai);
        adapters.put("DEEPSEEK", deepseek);
        adapters.put("OLLAMA", ollama);
        return new FallbackLLMProxy(adapters);
    }

    @Bean
    public AbstractRequestHandler requestChain(IUserRepository userRepository) {
        AuthCheckHandler auth = new AuthCheckHandler(userRepository);
        auth.setNext(new RateLimitHandler()).setNext(new SensitiveWordFilterHandler());
        return auth;
    }
}
