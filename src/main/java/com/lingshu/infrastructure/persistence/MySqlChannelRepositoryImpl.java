package com.lingshu.infrastructure.persistence;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lingshu.domain.model.ModelChannel;
import com.lingshu.domain.port.IChannelRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;

/** 实现 IChannelRepository：PO 与领域模型互转。 */
@Repository
public class MySqlChannelRepositoryImpl implements IChannelRepository {

    private final ModelChannelMapper mapper;

    public MySqlChannelRepositoryImpl(ModelChannelMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public List<ModelChannel> listEnabled() {
        List<ModelChannelPO> list = mapper.selectList(new LambdaQueryWrapper<ModelChannelPO>()
                .eq(ModelChannelPO::getEnabled, 1)
                .orderByAsc(ModelChannelPO::getPriority));
        List<ModelChannel> result = new ArrayList<>(list.size());
        for (ModelChannelPO po : list) {
            result.add(toDomain(po));
        }
        return result;
    }

    @Override
    public List<ModelChannel> listAll() {
        List<ModelChannelPO> list = mapper.selectList(new LambdaQueryWrapper<ModelChannelPO>()
                .orderByAsc(ModelChannelPO::getPriority));
        List<ModelChannel> result = new ArrayList<>(list.size());
        for (ModelChannelPO po : list) {
            result.add(toDomain(po));
        }
        return result;
    }

    @Override
    public Optional<ModelChannel> findById(Long id) {
        ModelChannelPO po = mapper.selectById(id);
        return po == null ? Optional.empty() : Optional.of(toDomain(po));
    }

    @Override
    public Long save(ModelChannel channel) {
        ModelChannelPO po = toPo(channel);
        if (po.getId() == null) {
            mapper.insert(po);
        } else {
            mapper.updateById(po);
        }
        return po.getId();
    }

    @Override
    public void updateEnabled(Long id, boolean enabled) {
        ModelChannelPO po = new ModelChannelPO();
        po.setId(id);
        po.setEnabled(enabled ? 1 : 0);
        mapper.updateById(po);
    }

    private ModelChannel toDomain(ModelChannelPO po) {
        ModelChannel channel = new ModelChannel();
        channel.setId(po.getId());
        channel.setChannelName(po.getChannelName());
        channel.setProvider(po.getProvider());
        channel.setModelName(po.getModelName());
        channel.setBaseUrl(po.getBaseUrl());
        channel.setApiKeyCipher(po.getApiKeyCipher());
        channel.setCostPer1k(po.getCostPer1k() == null ? BigDecimal.ZERO : po.getCostPer1k());
        channel.setAvgLatencyMs(po.getAvgLatencyMs() == null ? 0 : po.getAvgLatencyMs());
        channel.setPriority(po.getPriority() == null ? 1 : po.getPriority());
        channel.setEnabled(po.getEnabled() != null && po.getEnabled() == 1);
        return channel;
    }

    private ModelChannelPO toPo(ModelChannel channel) {
        ModelChannelPO po = new ModelChannelPO();
        po.setId(channel.getId());
        po.setChannelName(channel.getChannelName());
        po.setProvider(channel.getProvider());
        po.setModelName(channel.getModelName());
        po.setBaseUrl(channel.getBaseUrl() == null ? "" : channel.getBaseUrl());
        po.setApiKeyCipher(channel.getApiKeyCipher() == null ? "" : channel.getApiKeyCipher());
        po.setCostPer1k(channel.getCostPer1k() == null ? BigDecimal.ZERO : channel.getCostPer1k());
        po.setAvgLatencyMs(channel.getAvgLatencyMs());
        po.setPriority(channel.getPriority());
        po.setEnabled(channel.isEnabled() ? 1 : 0);
        return po;
    }
}
