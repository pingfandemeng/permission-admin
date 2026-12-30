package com.example.permission.modules.workflow.engine;

import lombok.Data;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 解析后的流程图
 */
@Data
public class ProcessGraph {

    private Map<String, ProcessNode> nodes = new LinkedHashMap<String, ProcessNode>();
    private ProcessNode start;
    private ProcessNode end;

    public ProcessNode require(String nodeId) {
        ProcessNode node = nodes.get(nodeId);
        if (node == null) {
            throw new IllegalArgumentException("流程节点不存在: " + nodeId);
        }
        return node;
    }
}
