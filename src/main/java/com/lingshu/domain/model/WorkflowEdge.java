package com.lingshu.domain.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** DAG 边：from -> to，可带条件与序号。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class WorkflowEdge {

    private String fromNodeId;
    private String toNodeId;
    private String condition = "";
    private int seqNo;
}
