package com.lingshu.domain.workflow.builder;

import com.lingshu.domain.model.WorkflowDefinition;
import com.lingshu.domain.model.WorkflowEdge;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 建造者：分步构建 DAG，build() 时做拓扑排序与环路检测。 */
public class WorkflowBuilder {

    private final String workflowKey;
    private String name = "未命名工作流";
    private int version = 1;
    private String dagJson;
    private final Map<String, Map<String, String>> nodeConfigs = new LinkedHashMap<>();
    private final Set<String> nodeTypes = new LinkedHashSet<>();
    private final List<WorkflowEdge> edges = new ArrayList<>();

    public WorkflowBuilder(String workflowKey) {
        this.workflowKey = workflowKey;
    }

    public WorkflowBuilder name(String name) {
        this.name = name;
        return this;
    }

    public WorkflowBuilder version(int version) {
        this.version = version;
        return this;
    }

    public WorkflowBuilder dagJson(String dagJson) {
        this.dagJson = dagJson;
        return this;
    }

    public WorkflowBuilder addNode(String nodeId, String type, String nodeName, Map<String, String> config) {
        if (nodeId == null || nodeId.isBlank()) {
            throw new IllegalStateException("节点 id 不能为空");
        }
        if (nodeConfigs.containsKey(nodeId)) {
            throw new IllegalStateException("节点 id 重复：" + nodeId);
        }
        Map<String, String> cfg = new LinkedHashMap<>();
        if (config != null) {
            cfg.putAll(config);
        }
        cfg.put("type", type == null ? "" : type);
        cfg.put("name", nodeName == null ? nodeId : nodeName);
        nodeConfigs.put(nodeId, cfg);
        nodeTypes.add(nodeId);
        return this;
    }

    public WorkflowBuilder addEdge(String from, String to, String condition) {
        if (!nodeConfigs.containsKey(from) || !nodeConfigs.containsKey(to)) {
            throw new IllegalStateException("边引用了不存在的节点：" + from + " -> " + to);
        }
        WorkflowEdge edge = new WorkflowEdge(from, to, condition == null ? "" : condition, edges.size());
        edges.add(edge);
        return this;
    }

    /** 拓扑排序（Kahn 入度法），有环时抛出带环路径的异常。 */
    public List<String> topologicalOrder() {
        Map<String, Integer> inDegree = new HashMap<>();
        Map<String, List<String>> adj = new HashMap<>();
        for (String id : nodeConfigs.keySet()) {
            inDegree.put(id, 0);
            adj.put(id, new ArrayList<>());
        }
        for (WorkflowEdge e : edges) {
            adj.get(e.getFromNodeId()).add(e.getToNodeId());
            inDegree.put(e.getToNodeId(), inDegree.get(e.getToNodeId()) + 1);
        }
        Deque<String> queue = new ArrayDeque<>();
        for (Map.Entry<String, Integer> entry : inDegree.entrySet()) {
            if (entry.getValue() == 0) {
                queue.add(entry.getKey());
            }
        }
        List<String> order = new ArrayList<>();
        while (!queue.isEmpty()) {
            String id = queue.poll();
            order.add(id);
            for (String next : adj.get(id)) {
                int d = inDegree.get(next) - 1;
                inDegree.put(next, d);
                if (d == 0) {
                    queue.add(next);
                }
            }
        }
        if (order.size() != nodeConfigs.size()) {
            List<String> cycle = new ArrayList<>();
            for (Map.Entry<String, Integer> entry : inDegree.entrySet()) {
                if (entry.getValue() > 0) {
                    cycle.add(entry.getKey());
                }
            }
            throw new IllegalStateException("图中有环，环上节点：" + String.join(" -> ", cycle));
        }
        return order;
    }

    public WorkflowDefinition build() {
        List<String> order = topologicalOrder();
        WorkflowDefinition definition = new WorkflowDefinition();
        definition.setWorkflowKey(workflowKey);
        definition.setName(name);
        definition.setVersion(version);
        definition.setDagJson(dagJson);
        definition.setEdges(new ArrayList<>(edges));
        definition.setNodeConfigs(new LinkedHashMap<>(nodeConfigs));
        definition.setNodeIds(order);
        return definition;
    }

    public Map<String, Map<String, String>> nodeConfigs() {
        return nodeConfigs;
    }

    public List<WorkflowEdge> edges() {
        return edges;
    }
}
