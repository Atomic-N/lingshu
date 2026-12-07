package com.lingshu.domain.port;

import com.lingshu.domain.model.ExecutionContext;
import java.util.Optional;

/** 用户端口：按 api_token 命中唯一索引单条查询。 */
public interface IUserRepository {

    /** 命中时返回只带 userId 与 role 的鉴权上下文。 */
    Optional<ExecutionContext> findByToken(String apiToken);
}
