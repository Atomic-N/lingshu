package com.lingshu.infrastructure.converter;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.Data;

/** DAG JSON 的结构化 DTO：Jackson 注解只允许出现在这一层。 */
@Data
public class WorkflowDefinitionDto {

    private String workflowKey;
    private String name;
    private List<NodeDto> nodes = new ArrayList<>();
    private List<EdgeDto> edges = new ArrayList<>();

    /** 节点定义。 */
    @Data
    public static class NodeDto {
        private String id;
        private String type;
        private String name;
        private Map<String, String> config = new LinkedHashMap<>();
    }

    /** 边定义。 */
    @Data
    public static class EdgeDto {
        private String from;
        private String to;
        private String condition = "";
    }
}
