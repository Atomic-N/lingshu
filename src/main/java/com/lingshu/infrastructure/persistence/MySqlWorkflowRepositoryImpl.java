package com.lingshu.infrastructure.persistence;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.lingshu.domain.model.WorkflowDefinition;
import com.lingshu.domain.model.WorkflowInstance;
import com.lingshu.domain.port.IWorkflowRepository;
import com.lingshu.domain.workflow.state.WorkflowStateFactory;
import com.lingshu.infrastructure.converter.WorkflowDefinitionConverter;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Repository;

/** 实现 IWorkflowRepository：状态还原走 WorkflowStateFactory，仓储内不写 switch。 */
@Repository
public class MySqlWorkflowRepositoryImpl implements IWorkflowRepository {

    private final WorkflowDefinitionMapper definitionMapper;
    private final WorkflowInstanceMapper instanceMapper;
    private final WorkflowDefinitionConverter converter;

    public MySqlWorkflowRepositoryImpl(WorkflowDefinitionMapper definitionMapper,
                                       WorkflowInstanceMapper instanceMapper,
                                       WorkflowDefinitionConverter converter) {
        this.definitionMapper = definitionMapper;
        this.instanceMapper = instanceMapper;
        this.converter = converter;
    }

    @Override
    public Long saveDefinition(WorkflowDefinition definition) {
        WorkflowDefinitionPO po = new WorkflowDefinitionPO();
        po.setWorkflowKey(definition.getWorkflowKey());
        po.setName(definition.getName());
        po.setVersion(definition.getVersion());
        po.setDagJson(definition.getDagJson());
        po.setStatus(definition.getStatus() == null ? "PUBLISHED" : definition.getStatus());
        po.setAuthorId(1L);
        definitionMapper.insert(po);
        return po.getId();
    }

    @Override
    public WorkflowDefinition findDefinition(Long id) {
        WorkflowDefinitionPO po = definitionMapper.selectById(id);
        if (po == null) {
            throw new IllegalStateException("工作流定义不存在：" + id);
        }
        return converter.toDefinition(po.getId(), po.getDagJson(), po.getVersion(), po.getStatus(), po.getName(), po.getWorkflowKey());
    }

    @Override
    public WorkflowDefinition findLatestByKey(String workflowKey) {
        WorkflowDefinitionPO po = definitionMapper.selectOne(new LambdaQueryWrapper<WorkflowDefinitionPO>()
                .eq(WorkflowDefinitionPO::getWorkflowKey, workflowKey)
                .orderByDesc(WorkflowDefinitionPO::getVersion)
                .last("limit 1"));
        if (po == null) {
            return null;
        }
        return converter.toDefinition(po.getId(), po.getDagJson(), po.getVersion(), po.getStatus(), po.getName(), po.getWorkflowKey());
    }

    @Override
    public int maxVersion(String workflowKey) {
        WorkflowDefinitionPO po = definitionMapper.selectOne(new LambdaQueryWrapper<WorkflowDefinitionPO>()
                .eq(WorkflowDefinitionPO::getWorkflowKey, workflowKey)
                .orderByDesc(WorkflowDefinitionPO::getVersion)
                .last("limit 1"));
        return po == null || po.getVersion() == null ? 0 : po.getVersion();
    }

    @Override
    public Long createInstance(WorkflowInstance instance) {
        WorkflowInstancePO po = new WorkflowInstancePO();
        po.setDefinitionId(instance.getDefinitionId());
        po.setWorkflowKey(instance.getWorkflowKey());
        po.setStatus(instance.getStatus());
        po.setCurrentNode(instance.getCurrentNode() == null ? "" : instance.getCurrentNode());
        po.setErrorMsg(instance.getErrorMsg() == null ? "" : instance.getErrorMsg());
        instanceMapper.insert(po);
        return po.getId();
    }

    @Override
    public WorkflowInstance findInstance(Long id) {
        WorkflowInstancePO po = instanceMapper.selectById(id);
        if (po == null) {
            throw new IllegalStateException("工作流实例不存在：" + id);
        }
        return toInstance(po);
    }

    @Override
    public List<WorkflowInstance> listInstances() {
        List<WorkflowInstancePO> list = instanceMapper.selectList(new LambdaQueryWrapper<WorkflowInstancePO>()
                .orderByDesc(WorkflowInstancePO::getId)
                .last("limit 50"));
        List<WorkflowInstance> result = new ArrayList<>(list.size());
        for (WorkflowInstancePO po : list) {
            result.add(toInstance(po));
        }
        return result;
    }

    @Override
    public int updateStatus(Long instanceId, String currentStatus, String targetStatus, String currentNode, String errorMsg) {
        // 状态合法性统一交给状态工厂判定，仓储只负责落库
        if (!WorkflowStateFactory.supports(targetStatus)) {
            throw new IllegalStateException("非法目标状态：" + targetStatus);
        }
        LocalDateTime now = LocalDateTime.now();
        UpdateWrapper<WorkflowInstancePO> wrapper = new UpdateWrapper<>();
        wrapper.eq("id", instanceId).eq("status", currentStatus);
        wrapper.set("status", targetStatus);
        wrapper.set("current_node", currentNode == null ? "" : currentNode);
        wrapper.set("error_msg", errorMsg == null ? "" : errorMsg);
        if ("RUNNING".equals(targetStatus) && "DRAFT".equals(currentStatus)) {
            wrapper.set("started_at", now);
        }
        if ("COMPLETED".equals(targetStatus) || "FAILED".equals(targetStatus)) {
            wrapper.set("finished_at", now);
        }
        return instanceMapper.update(null, wrapper);
    }

    private WorkflowInstance toInstance(WorkflowInstancePO po) {
        WorkflowInstance instance = new WorkflowInstance();
        instance.setId(po.getId());
        instance.setDefinitionId(po.getDefinitionId());
        instance.setWorkflowKey(po.getWorkflowKey());
        // 用工厂按 status 字符串还原状态对象，避免仓储里的 switch
        instance.setStatus(WorkflowStateFactory.of(po.getStatus()).name());
        instance.setCurrentNode(po.getCurrentNode());
        instance.setErrorMsg(po.getErrorMsg());
        instance.setStartedAt(po.getStartedAt());
        instance.setFinishedAt(po.getFinishedAt());
        return instance;
    }
}
