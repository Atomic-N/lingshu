package com.lingshu.domain.port;

import com.lingshu.domain.model.ModelChannel;
import java.util.List;
import java.util.Optional;

/** 渠道端口。 */
public interface IChannelRepository {

    List<ModelChannel> listEnabled();

    List<ModelChannel> listAll();

    Optional<ModelChannel> findById(Long id);

    Long save(ModelChannel channel);

    void updateEnabled(Long id, boolean enabled);
}
