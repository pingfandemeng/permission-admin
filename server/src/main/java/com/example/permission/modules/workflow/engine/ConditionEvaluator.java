package com.example.permission.modules.workflow.engine;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.List;

/**
 * 条件表达式计算
 */
@Component
public class ConditionEvaluator {

    public boolean match(ProcessBranch branch, JsonNode form) {
        if (Boolean.TRUE.equals(branch.getDefaultBranch())) {
            return true;
        }
        List<ProcessCondition> conditions = branch.getConditions();
        if (conditions == null || conditions.isEmpty()) {
            return false;
        }
        boolean or = "or".equalsIgnoreCase(branch.getLogic());
        for (ProcessCondition condition : conditions) {
            boolean hit = matchOne(condition, form);
            if (or && hit) {
                return true;
            }
            if (!or && !hit) {
                return false;
            }
        }
        return !or;
    }

    public ProcessBranch choose(ProcessNode node, JsonNode form) {
        ProcessBranch fallback = null;
        ProcessBranch best = null;
        if (node.getBranches() == null) {
            return null;
        }
        for (ProcessBranch branch : node.getBranches()) {
            if (Boolean.TRUE.equals(branch.getDefaultBranch())) {
                fallback = branch;
                continue;
            }
            if (match(branch, form)) {
                if (best == null || priority(branch) < priority(best)) {
                    best = branch;
                }
            }
        }
        return best != null ? best : fallback;
    }

    private int priority(ProcessBranch branch) {
        return branch.getPriority() == null ? 100 : branch.getPriority();
    }

    private boolean matchOne(ProcessCondition condition, JsonNode form) {
        if (condition == null || !StringUtils.hasText(condition.getField()) || form == null) {
            return false;
        }
        JsonNode actual = form.get(condition.getField());
        String op = condition.getOp() == null ? "eq" : condition.getOp().trim().toLowerCase();
        if ("eq".equals(op)) {
            return equalsValue(actual, condition.getValue());
        }
        if ("ne".equals(op)) {
            return !equalsValue(actual, condition.getValue());
        }
        if ("contains".equals(op)) {
            return actual != null && !actual.isNull() && actual.asText("").contains(String.valueOf(condition.getValue()));
        }
        BigDecimal left = toDecimal(actual);
        BigDecimal right = toDecimal(condition.getValue());
        if (left == null || right == null) {
            return false;
        }
        int cmp = left.compareTo(right);
        if ("gt".equals(op)) {
            return cmp > 0;
        }
        if ("gte".equals(op)) {
            return cmp >= 0;
        }
        if ("lt".equals(op)) {
            return cmp < 0;
        }
        if ("lte".equals(op)) {
            return cmp <= 0;
        }
        return false;
    }

    private boolean equalsValue(JsonNode actual, Object expected) {
        if (actual == null || actual.isNull()) {
            return expected == null;
        }
        if (expected == null) {
            return false;
        }
        if (actual.isBoolean() || expected instanceof Boolean) {
            return actual.asBoolean() == Boolean.parseBoolean(String.valueOf(expected))
                    || String.valueOf(actual.asBoolean()).equalsIgnoreCase(String.valueOf(expected));
        }
        if (actual.isNumber() || expected instanceof Number) {
            BigDecimal left = toDecimal(actual);
            BigDecimal right = toDecimal(expected);
            return left != null && right != null && left.compareTo(right) == 0;
        }
        return actual.asText("").equals(String.valueOf(expected));
    }

    private BigDecimal toDecimal(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        return toDecimal(node.isNumber() ? node.decimalValue() : node.asText());
    }

    private BigDecimal toDecimal(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return new BigDecimal(String.valueOf(value));
        } catch (Exception e) {
            return null;
        }
    }
}
