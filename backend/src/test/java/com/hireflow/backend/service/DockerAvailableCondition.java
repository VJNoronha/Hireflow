package com.hireflow.backend.service;

import org.junit.jupiter.api.extension.ConditionEvaluationResult;
import org.junit.jupiter.api.extension.ExecutionCondition;
import org.junit.jupiter.api.extension.ExtensionContext;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

public class DockerAvailableCondition implements ExecutionCondition {

    @Override
    public ConditionEvaluationResult evaluateExecutionCondition(ExtensionContext context) {
        try {
            // Execute 'docker ps' to verify daemon responsiveness
            Process process = Runtime.getRuntime().exec(new String[]{"docker", "ps"});
            boolean completed = process.waitFor(3, TimeUnit.SECONDS);
            if (completed && process.exitValue() == 0) {
                return ConditionEvaluationResult.enabled("Docker daemon is running and responsive.");
            }
        } catch (IOException | InterruptedException e) {
            // Fall through to disabled status
        }
        return ConditionEvaluationResult.disabled("Docker daemon is not running. Sandbox tests skipped.");
    }
}
