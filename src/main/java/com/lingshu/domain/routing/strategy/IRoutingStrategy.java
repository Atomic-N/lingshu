package com.lingshu.domain.routing.strategy;

import com.lingshu.domain.model.ModelChannel;
import com.lingshu.domain.model.UnifiedChatRequest;
import java.util.List;

/** 选路算法契约：输入候选渠道，输出有序主备链。 */
public interface IRoutingStrategy {

    String name();

    List<ModelChannel> select(List<ModelChannel> candidates, UnifiedChatRequest request);
}
