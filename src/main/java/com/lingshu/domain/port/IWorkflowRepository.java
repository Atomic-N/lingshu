package com.lingshu.domain.port;

import com.lingshu.domain.model.WorkflowDefinition;
import com.lingshu.domain.model.WorkflowInstance;
import java.util.List;

/** 定义与实例的读写端口。 */
public interface IWorkflowRepository {

    Long saveDefinition(WorkflowDefinition definition);

    WorkflowDefinition findDefinition(Long id);

    WorkflowDefinition findLatestByKey(String workflowKey);

    int maxVersion(String workflowKey);

    Long createInstance(WorkflowInstance instance);

    WorkflowInstance findInstance(Long id);

    List<WorkflowInstance> listInstances();

    /**
     * 状态迁移落库：以 CAS 语义更新 status，并按目标态写 current_node / started_at / finished_at / error_msg。
     *
     * @return 受影响行数，0 表示并发冲突
     */
    int updateStatus(Long instanceId, String currentStatus, String targetStatus, String currentNode, String errorMsg);
}
