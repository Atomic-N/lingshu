package com.lingshu.domain.port;

import com.lingshu.domain.model.NodeResult;
import java.util.List;

/** 节点日志端口。 */
public interface INodeLogRepository {

    void append(Long instanceId, NodeResult result);

    List<NodeResult> listByInstance(Long instanceId);
}
