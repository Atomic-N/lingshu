package com.lingshu.presentation.controller;

import com.lingshu.application.filter.AbstractRequestHandler;
import com.lingshu.domain.model.ExecutionContext;
import com.lingshu.domain.model.ModelChannel;
import com.lingshu.domain.port.IChannelRepository;
import com.lingshu.domain.port.IUserRepository;
import com.lingshu.infrastructure.adapter.ApiKeyCipher;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 渠道接口：查询对登录用户开放，写操作仅 ADMIN。 */
@RestController
@RequestMapping("/api/channels")
public class ModelChannelController {

    private final IChannelRepository channelRepository;
    private final IUserRepository userRepository;
    private final ApiKeyCipher apiKeyCipher;

    public ModelChannelController(IChannelRepository channelRepository,
                                  IUserRepository userRepository,
                                  ApiKeyCipher apiKeyCipher) {
        this.channelRepository = channelRepository;
        this.userRepository = userRepository;
        this.apiKeyCipher = apiKeyCipher;
    }

    @GetMapping
    public List<Map<String, Object>> list() {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (ModelChannel channel : channelRepository.listAll()) {
            rows.add(view(channel));
        }
        return rows;
    }

    @PostMapping
    public Map<String, Object> create(@RequestHeader(value = "Authorization", required = false) String authorization,
                                      @RequestBody Map<String, Object> body) {
        String token = bearer(authorization);
        Optional<ExecutionContext> auth = userRepository.findByToken(token);
        if (auth.isEmpty()) {
            throw new AbstractRequestHandler.ApiException(401, "令牌无效或用户已停用");
        }
        if (!"ADMIN".equalsIgnoreCase(auth.get().getRole())) {
            throw new AbstractRequestHandler.ApiException(403, "仅管理员可以新增模型渠道");
        }
        ModelChannel channel = new ModelChannel();
        channel.setChannelName(String.valueOf(body.getOrDefault("channelName", "unnamed")));
        channel.setProvider(String.valueOf(body.getOrDefault("provider", "OPENAI")).toUpperCase());
        channel.setModelName(String.valueOf(body.getOrDefault("modelName", "gpt-4o-mini")));
        channel.setBaseUrl(String.valueOf(body.getOrDefault("baseUrl", "")));
        String plainKey = body.get("apiKey") == null ? "" : String.valueOf(body.get("apiKey"));
        channel.setApiKeyCipher(plainKey.isBlank() ? "SIMULATED" : apiKeyCipher.encrypt(plainKey));
        channel.setCostPer1k(new BigDecimal(String.valueOf(body.getOrDefault("costPer1k", "0"))));
        channel.setAvgLatencyMs(Integer.parseInt(String.valueOf(body.getOrDefault("avgLatencyMs", "0"))));
        channel.setPriority(Integer.parseInt(String.valueOf(body.getOrDefault("priority", "1"))));
        channel.setEnabled(Boolean.parseBoolean(String.valueOf(body.getOrDefault("enabled", "true"))));
        Long id = channelRepository.save(channel);
        channel.setId(id);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", id);
        result.put("channel", view(channel));
        result.put("apiKeyEcho", plainKey.isBlank() ? "" : apiKeyCipher.mask(plainKey));
        return result;
    }

    private Map<String, Object> view(ModelChannel channel) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", channel.getId());
        row.put("channelName", channel.getChannelName());
        row.put("provider", channel.getProvider());
        row.put("modelName", channel.getModelName());
        row.put("baseUrl", channel.getBaseUrl());
        row.put("apiKeyCipher", channel.getApiKeyCipher() == null || channel.getApiKeyCipher().isBlank()
                ? "" : apiKeyCipher.mask(channel.getApiKeyCipher()));
        row.put("costPer1k", channel.getCostPer1k());
        row.put("avgLatencyMs", channel.getAvgLatencyMs());
        row.put("priority", channel.getPriority());
        row.put("enabled", channel.isEnabled());
        return row;
    }

    private String bearer(String authorization) {
        if (authorization == null) {
            return "";
        }
        String value = authorization.trim();
        return value.toLowerCase().startsWith("bearer ") ? value.substring(7).trim() : value;
    }
}
