package com.lingshu.application.filter;

import com.lingshu.domain.model.ExecutionContext;
import com.lingshu.domain.model.UnifiedChatRequest;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** 责任链第 3 段：敏感词拦截，命中返回 400 并回显命中的词。 */
public class SensitiveWordFilterHandler extends AbstractRequestHandler {

    private final List<String> words = new ArrayList<>();

    public SensitiveWordFilterHandler() {
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("sensitive-words.txt")) {
            if (in != null) {
                BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                String line;
                while ((line = reader.readLine()) != null) {
                    String w = line.trim();
                    if (!w.isEmpty()) {
                        words.add(w);
                    }
                }
            }
        } catch (Exception ignored) {
            // 词库缺失时退化为不过滤
        }
    }

    @Override
    protected void doHandle(UnifiedChatRequest request, ExecutionContext ctx) {
        String text = request.effectiveInput();
        for (String word : words) {
            if (text != null && text.contains(word)) {
                throw new ApiException(400, "命中敏感词：" + word);
            }
        }
        ctx.trace("责任链", "SensitiveWordFilterHandler.doHandle()", "敏感词检查通过，词库 " + words.size() + " 条");
    }
}
