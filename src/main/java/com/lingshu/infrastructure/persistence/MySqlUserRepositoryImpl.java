package com.lingshu.infrastructure.persistence;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lingshu.domain.model.ExecutionContext;
import com.lingshu.domain.port.IUserRepository;
import java.util.Optional;
import org.springframework.stereotype.Repository;

/** 实现 IUserRepository：api_token 唯一索引单条查询。 */
@Repository
public class MySqlUserRepositoryImpl implements IUserRepository {

    private final SysUserMapper mapper;

    public MySqlUserRepositoryImpl(SysUserMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public Optional<ExecutionContext> findByToken(String apiToken) {
        if (apiToken == null || apiToken.isBlank()) {
            return Optional.empty();
        }
        SysUserPO po = mapper.selectOne(new LambdaQueryWrapper<SysUserPO>()
                .eq(SysUserPO::getApiToken, apiToken)
                .eq(SysUserPO::getEnabled, 1)
                .last("limit 1"));
        if (po == null) {
            return Optional.empty();
        }
        ExecutionContext auth = new ExecutionContext();
        auth.setUserId(po.getId());
        auth.setRole(po.getRole());
        return Optional.of(auth);
    }
}
