package com.lingshu.application.filter;

import com.lingshu.domain.model.ExecutionContext;
import com.lingshu.domain.model.UnifiedChatRequest;
import com.lingshu.domain.port.IUserRepository;
import java.util.Optional;

/** 责任链第 1 段：按 Bearer 令牌查 sys_users，不存在返回 401。 */
public class AuthCheckHandler extends AbstractRequestHandler {

    private final IUserRepository userRepository;

    public AuthCheckHandler(IUserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    protected void doHandle(UnifiedChatRequest request, ExecutionContext ctx) {
        String token = request.getApiToken();
        if (token == null || token.isBlank()) {
            throw new ApiException(401, "缺少 Authorization: Bearer <token>");
        }
        Optional<ExecutionContext> auth = userRepository.findByToken(token);
        if (auth.isEmpty()) {
            throw new ApiException(401, "令牌无效或用户已停用");
        }
        ctx.setUserId(auth.get().getUserId());
        ctx.setRole(auth.get().getRole());
        ctx.trace("责任链", "AuthCheckHandler.doHandle()", "令牌通过，userId=" + ctx.getUserId() + "，role=" + ctx.getRole());
    }
}
