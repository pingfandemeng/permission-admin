package com.example.permission.modules.workflow.engine;

import com.example.permission.common.exception.ServiceException;
import com.example.permission.modules.workflow.support.WfJson;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;

/**
 * 流程配置解析与发布校验
 */
@Component
@RequiredArgsConstructor
public class ProcessGraphParser {

    private final WfJson wfJson;

    public ProcessGraph parse(String json) {
        if (!StringUtils.hasText(json)) {
            throw new ServiceException("流程配置不能为空");
        }
        JsonNode root = wfJson.readTree(json);
        JsonNode nodes = root.get("nodes");
        if (nodes == null || !nodes.isArray() || nodes.size() == 0) {
            throw new ServiceException("流程至少需要一个节点");
        }
        ProcessGraph graph = new ProcessGraph();
        for (JsonNode item : nodes) {
            ProcessNode node = wfJson.read(item.toString(), ProcessNode.class);
            if (node == null || !StringUtils.hasText(node.getId()) || !StringUtils.hasText(node.getType())) {
                throw new ServiceException("流程节点缺少 id 或 type");
            }
            if (graph.getNodes().containsKey(node.getId())) {
                throw new ServiceException("流程节点 ID 重复: " + node.getId());
            }
            graph.getNodes().put(node.getId(), node);
            if ("start".equals(node.getType())) {
                if (graph.getStart() != null) {
                    throw new ServiceException("流程只能有一个开始节点");
                }
                graph.setStart(node);
            }
            if ("end".equals(node.getType())) {
                if (graph.getEnd() != null) {
                    throw new ServiceException("流程只能有一个结束节点");
                }
                graph.setEnd(node);
            }
        }
        validate(graph);
        return graph;
    }

    public void validate(ProcessGraph graph) {
        if (graph.getStart() == null || graph.getEnd() == null) {
            throw new ServiceException("流程必须包含开始节点和结束节点");
        }
        if (!StringUtils.hasText(graph.getStart().getNext())) {
            throw new ServiceException("开始节点必须指向下一节点");
        }
        for (ProcessNode node : graph.getNodes().values()) {
            if ("approve".equals(node.getType())) {
                String type = node.getAssigneeType() == null ? "user" : node.getAssigneeType();
                boolean needIds = "user".equals(type) || "role".equals(type);
                if (needIds && (node.getAssigneeIds() == null || node.getAssigneeIds().isEmpty())) {
                    throw new ServiceException("审批节点「" + node.getName() + "」未配置审批人");
                }
                if (!"user".equals(type) && !"role".equals(type) && !"deptLeader".equals(type)
                        && !"parentLeader".equals(type) && !"nLevelLeader".equals(type)
                        && !"specifiedDeptLeader".equals(type) && !"deptPost".equals(type)) {
                    throw new ServiceException("审批节点「" + node.getName() + "」审批人类型不支持");
                }
                if (("specifiedDeptLeader".equals(type) || "deptPost".equals(type)) && node.getDeptId() == null) {
                    throw new ServiceException("审批节点「" + node.getName() + "」未指定部门");
                }
                if ("deptPost".equals(type) && node.getPostId() == null) {
                    throw new ServiceException("审批节点「" + node.getName() + "」未指定岗位");
                }
                requireNext(graph, node.getNext(), node.getName());
            } else if ("condition".equals(node.getType())) {
                if (node.getBranches() == null || node.getBranches().isEmpty()) {
                    throw new ServiceException("条件节点「" + node.getName() + "」未配置分支");
                }
                boolean hasDefault = false;
                for (ProcessBranch branch : node.getBranches()) {
                    if (Boolean.TRUE.equals(branch.getDefaultBranch())) {
                        hasDefault = true;
                    }
                    requireNext(graph, branch.getNext(), node.getName());
                }
                if (!hasDefault) {
                    throw new ServiceException("条件节点「" + node.getName() + "」必须配置默认分支");
                }
            } else if ("cc".equals(node.getType()) || "start".equals(node.getType())) {
                requireNext(graph, node.getNext(), node.getName());
            } else if (!"end".equals(node.getType())) {
                throw new ServiceException("不支持的节点类型: " + node.getType());
            }
        }
        detectCycle(graph);
    }

    private void requireNext(ProcessGraph graph, String next, String nodeName) {
        if (!StringUtils.hasText(next) || !graph.getNodes().containsKey(next)) {
            throw new ServiceException("节点「" + nodeName + "」的下一节点无效");
        }
    }

    private void detectCycle(ProcessGraph graph) {
        Set<String> visiting = new HashSet<String>();
        Set<String> visited = new HashSet<String>();
        walk(graph, graph.getStart().getId(), visiting, visited);
    }

    private void walk(ProcessGraph graph, String nodeId, Set<String> visiting, Set<String> visited) {
        if (visiting.contains(nodeId)) {
            throw new ServiceException("流程存在循环: " + nodeId);
        }
        if (!visited.add(nodeId)) {
            return;
        }
        visiting.add(nodeId);
        ProcessNode node = graph.require(nodeId);
        if ("condition".equals(node.getType())) {
            for (ProcessBranch branch : node.getBranches()) {
                walk(graph, branch.getNext(), visiting, visited);
            }
        } else if (!"end".equals(node.getType()) && StringUtils.hasText(node.getNext())) {
            walk(graph, node.getNext(), visiting, visited);
        }
        visiting.remove(nodeId);
    }

    public boolean reachableEnd(ProcessGraph graph) {
        Set<String> seen = new HashSet<String>();
        return reach(graph, graph.getStart().getId(), seen);
    }

    private boolean reach(ProcessGraph graph, String nodeId, Set<String> seen) {
        if (!seen.add(nodeId)) {
            return false;
        }
        ProcessNode node = graph.require(nodeId);
        if ("end".equals(node.getType())) {
            return true;
        }
        if ("condition".equals(node.getType())) {
            for (ProcessBranch branch : node.getBranches()) {
                if (reach(graph, branch.getNext(), seen)) {
                    return true;
                }
            }
            return false;
        }
        return StringUtils.hasText(node.getNext()) && reach(graph, node.getNext(), seen);
    }

    public Iterator<ProcessNode> iterator(ProcessGraph graph) {
        return graph.getNodes().values().iterator();
    }
}
