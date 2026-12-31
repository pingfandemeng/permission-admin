package com.example.permission.modules.workflow.service;

import com.example.permission.common.exception.ServiceException;
import com.example.permission.modules.workflow.engine.ProcessGraph;
import com.example.permission.modules.workflow.engine.ProcessNode;
import com.example.permission.modules.workflow.support.WfJson;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class FieldPolicyService {

    private final WfJson wfJson;
    private final FormSchemaValidator schemaValidator;

    public Map<String, String> accessOf(ProcessGraph graph, String nodeId, boolean starter, boolean ccOnly, boolean admin) {
        Map<String, String> access = new LinkedHashMap<String, String>();
        if (admin) {
            return access;
        }
        ProcessNode node = null;
        if (StringUtils.hasText(nodeId) && graph.getNodes().containsKey(nodeId)) {
            node = graph.require(nodeId);
        } else if (starter) {
            node = graph.getStart();
        }
        if (node != null && node.getFieldAccess() != null && !node.getFieldAccess().isEmpty()) {
            access.putAll(node.getFieldAccess());
        }
        if (ccOnly) {
            Map<String, String> ccAccess = new LinkedHashMap<String, String>();
            for (Map.Entry<String, String> entry : access.entrySet()) {
                ccAccess.put(entry.getKey(), "hidden".equals(entry.getValue()) ? "hidden" : "readonly");
            }
            return ccAccess;
        }
        return access;
    }

    public Map<String, Object> project(Map<String, Object> formData, String schemaJson, Map<String, String> access, boolean admin) {
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        if (formData == null) {
            return result;
        }
        if (admin || access == null || access.isEmpty()) {
            result.putAll(formData);
            return result;
        }
        for (String key : schemaValidator.fieldKeys(schemaJson)) {
            String mode = access.get(key);
            if (mode == null) {
                mode = "hidden";
            }
            if (!"hidden".equals(mode) && formData.containsKey(key)) {
                result.put(key, formData.get(key));
            }
        }
        if (formData.containsKey("roleName") && result.containsKey("roleId")) {
            result.put("roleName", formData.get("roleName"));
        }
        if (formData.containsKey("highRisk")) {
            result.put("highRisk", formData.get("highRisk"));
        }
        return result;
    }

    public Map<String, Object> mergePatch(Map<String, Object> current, Map<String, Object> patch,
                                          Map<String, String> access, String schemaJson) {
        Map<String, Object> merged = new LinkedHashMap<String, Object>();
        if (current != null) {
            merged.putAll(current);
        }
        if (patch == null || patch.isEmpty()) {
            return merged;
        }
        Set<String> keys = schemaValidator.fieldKeys(schemaJson);
        for (Map.Entry<String, Object> entry : patch.entrySet()) {
            String key = entry.getKey();
            if (!keys.contains(key)) {
                throw new ServiceException("不能写入未定义字段: " + key);
            }
            String mode = access == null ? "edit" : access.get(key);
            if (mode == null) {
                mode = "hidden";
            }
            if (!"edit".equals(mode)) {
                throw new ServiceException("字段不可编辑: " + key);
            }
            merged.put(key, entry.getValue());
        }
        return merged;
    }

    public Object schemaObject(String schemaJson) {
        return wfJson.readValue(schemaJson);
    }

    public JsonNode schemaTree(String schemaJson) {
        return wfJson.readTree(schemaJson);
    }
}
