package com.example.permission.modules.workflow.engine;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConditionEvaluatorTest {

    private final ConditionEvaluator evaluator = new ConditionEvaluator();
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void highRiskBranchWinsOverDefault() throws Exception {
        ProcessNode node = new ProcessNode();
        ProcessBranch high = new ProcessBranch();
        high.setPriority(1);
        high.setDefaultBranch(false);
        high.setLogic("and");
        high.setNext("approve_super");
        ProcessCondition condition = new ProcessCondition();
        condition.setField("highRisk");
        condition.setOp("eq");
        condition.setValue(true);
        high.setConditions(Collections.singletonList(condition));

        ProcessBranch fallback = new ProcessBranch();
        fallback.setPriority(99);
        fallback.setDefaultBranch(true);
        fallback.setNext("cc_starter");
        node.setBranches(java.util.Arrays.asList(high, fallback));

        ProcessBranch chosen = evaluator.choose(node, mapper.readTree("{\"highRisk\":true}"));
        assertEquals("approve_super", chosen.getNext());

        ProcessBranch normal = evaluator.choose(node, mapper.readTree("{\"highRisk\":false}"));
        assertEquals("cc_starter", normal.getNext());
    }

    @Test
    void numericCompare() throws Exception {
        ProcessCondition condition = new ProcessCondition();
        condition.setField("amount");
        condition.setOp("gt");
        condition.setValue(500);
        ProcessBranch branch = new ProcessBranch();
        branch.setDefaultBranch(false);
        branch.setLogic("and");
        branch.setConditions(Collections.singletonList(condition));
        assertTrue(evaluator.match(branch, mapper.readTree("{\"amount\":800}")));
        assertFalse(evaluator.match(branch, mapper.readTree("{\"amount\":100}")));
    }
}
