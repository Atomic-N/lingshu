package com.lingshu.infrastructure.persistence;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lingshu.domain.model.NodeResult;
import com.lingshu.domain.port.INodeLogRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Repository;

/** 实现 INodeLogRepository：写 node_execution_logs 并回读。 */
@Repository
public class MySqlNodeLogRepositoryImpl implements INodeLogRepository {

    private final NodeExecutionLogMapper mapper;

    public MySqlNodeLogRepositoryImpl(NodeExecutionLogMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public void append(Long instanceId, NodeResult result) {
        NodeExecutionLogPO po = new NodeExecutionLogPO();
        po.setInstanceId(instanceId);
        po.setNodeId(result.getNodeId());
        po.setNodeType(result.getNodeType() == null ? "" : result.getNodeType());
        po.setPromptTokens(result.getPromptTokens());
        po.setCompletionTokens(result.getCompletionTokens());
        po.setCost(result.getCost() == null ? BigDecimal.ZERO : result.getCost());
        po.setGatewayCostMs(result.getGatewayCostMs());
        po.setFallbackCostMs(result.getFallbackCostMs());
        po.setTrace(result.getTrace());
        mapper.insert(po);
    }

    @Override
    public List<NodeResult> listByInstance(Long instanceId) {
        List<NodeExecutionLogPO> list = mapper.selectList(new LambdaQueryWrapper<NodeExecutionLogPO>()
                .eq(NodeExecutionLogPO::getInstanceId, instanceId)
                .orderByAsc(NodeExecutionLogPO::getId));
        List<NodeResult> results = new ArrayList<>(list.size());
        for (NodeExecutionLogPO po : list) {
            NodeResult r = new NodeResult();
            r.setNodeId(po.getNodeId());
            r.setNodeType(po.getNodeType());
            r.setPromptTokens(po.getPromptTokens() == null ? 0 : po.getPromptTokens());
            r.setCompletionTokens(po.getCompletionTokens() == null ? 0 : po.getCompletionTokens());
            r.setCost(po.getCost() == null ? BigDecimal.ZERO : po.getCost());
            r.setGatewayCostMs(po.getGatewayCostMs() == null ? 0 : po.getGatewayCostMs());
            r.setFallbackCostMs(po.getFallbackCostMs() == null ? 0 : po.getFallbackCostMs());
            r.setTrace(po.getTrace());
            results.add(r);
        }
        return results;
    }
}
