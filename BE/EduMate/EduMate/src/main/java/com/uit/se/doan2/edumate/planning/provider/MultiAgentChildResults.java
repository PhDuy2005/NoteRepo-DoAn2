package com.uit.se.doan2.edumate.planning.provider;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import com.uit.se.doan2.edumate.planning.service.PlanningExecutionContext;

/** Collects child results within the remaining shared compute deadline. */
final class MultiAgentChildResults {
    private MultiAgentChildResults() { }

    static List<String> await(List<Future<String>> futures, PlanningExecutionContext context)
            throws InterruptedException, ExecutionException, TimeoutException {
        var results = new ArrayList<String>();
        for (Future<String> future : futures) {
            String result = future.get(Math.max(1, context.remainingComputeTime().toMillis()), TimeUnit.MILLISECONDS);
            if (result == null) {
                throw new IllegalStateException("delegation failed");
            }
            results.add(result);
        }
        return results;
    }

    static boolean isFinalTool(String name) {
        return "validate_plan".equals(name) || "report_critique".equals(name);
    }

    static boolean successful(String name, String result) {
        if (!"report_critique".equals(name)) {
            return true;
        }
        try {
            return "OK".equals(SingleAgentTools.JSON.readTree(result).path("code").asString());
        } catch (RuntimeException invalid) {
            return false;
        }
    }
}
