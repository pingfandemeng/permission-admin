package com.example.permission.modules.workflow.service;

import com.example.permission.common.exception.ServiceException;
import com.example.permission.modules.workflow.support.WfJson;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Collection;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class FormSchemaValidator {

    private static final Set<String> TYPES = new HashSet<String>();

    static {
        TYPES.add("input");
        TYPES.add("textarea");
        TYPES.add("number");
        TYPES.add("date");
        TYPES.add("datetime");
        TYPES.add("radio");
        TYPES.add("checkbox");
        TYPES.add("select");
        TYPES.add("switch");
        TYPES.add("user");
        TYPES.add("dept");
        TYPES.add("post");
        TYPES.add("role");
        TYPES.add("group");
    }

    private final WfJson wfJson;

    public void validateSchema(Object schema) {
        JsonNode root = wfJson.readTree(wfJson.write(schema == null ? "{\"fields\":[]}" : schema));
        JsonNode fields = root.get("fields");
        if (fields == null || !fields.isArray()) {
            throw new ServiceException("表单必须包含 fields 数组");
        }
        Set<String> keys = new HashSet<String>();
        for (JsonNode field : fields) {
            String key = text(field, "fieldKey");
            String type = text(field, "type");
            if (!StringUtils.hasText(key) || !key.matches("^[a-zA-Z][a-zA-Z0-9_]{0,63}$")) {
                throw new ServiceException("字段标识不合法");
            }
            if (!keys.add(key)) {
                throw new ServiceException("字段标识重复: " + key);
            }
            if (!TYPES.contains(type)) {
                throw new ServiceException("不支持的字段类型: " + type);
            }
        }
    }

    public void validateSubmit(String schemaJson, Map<String, Object> formData, Map<String, String> access, boolean enforceRequired) {
        JsonNode root = wfJson.readTree(schemaJson);
        JsonNode fields = root.get("fields");
        if (fields == null) {
            return;
        }
        for (JsonNode field : fields) {
            String key = text(field, "fieldKey");
            String mode = access == null ? "edit" : access.get(key);
            if (mode == null) {
                mode = access == null || access.isEmpty() ? "edit" : "hidden";
            }
            Object value = formData == null ? null : formData.get(key);
            if (("hidden".equals(mode) || "readonly".equals(mode)) && formData != null && formData.containsKey(key) && !isEmpty(value)
                    && enforceRequired) {
                throw new ServiceException("不能填写无权编辑的字段: " + text(field, "label"));
            }
            if ("hidden".equals(mode) || "readonly".equals(mode)) {
                continue;
            }
            boolean required = field.path("required").asBoolean(false);
            if (enforceRequired && required && isEmpty(value)) {
                throw new ServiceException("请填写" + text(field, "label"));
            }
        }
        if (formData != null) {
            Set<String> allowed = fieldKeys(schemaJson);
            for (String key : formData.keySet()) {
                if (!allowed.contains(key) && !"roleName".equals(key) && !"highRisk".equals(key)) {
                    throw new ServiceException("包含未定义字段: " + key);
                }
            }
        }
    }

    public Set<String> fieldKeys(String schemaJson) {
        Set<String> keys = new HashSet<String>();
        JsonNode fields = wfJson.readTree(schemaJson).get("fields");
        if (fields != null && fields.isArray()) {
            for (JsonNode field : fields) {
                keys.add(text(field, "fieldKey"));
            }
        }
        return keys;
    }

    public Map<String, String> startAccess(String schemaJson) {
        LinkedHashMap<String, String> access = new LinkedHashMap<String, String>();
        JsonNode fields = wfJson.readTree(schemaJson).get("fields");
        if (fields != null) {
            for (JsonNode field : fields) {
                access.put(text(field, "fieldKey"), "edit");
            }
        }
        return access;
    }

    private boolean isEmpty(Object value) {
        if (value == null) {
            return true;
        }
        if (value instanceof String) {
            return !StringUtils.hasText((String) value);
        }
        if (value instanceof Collection) {
            return ((Collection<?>) value).isEmpty();
        }
        return false;
    }

    private String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? "" : value.asText("");
    }

    public Iterator<String> iterator(Set<String> keys) {
        return keys.iterator();
    }
}
