package com.hireflow.backend.service;

import com.hireflow.backend.domain.SubmissionLanguage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Component
@Slf4j
public class SandboxExecutor {

    public ExecutionResult execute(String code, SubmissionLanguage language, String input, int timeoutSeconds) {
        String base64Code = Base64.getEncoder().encodeToString(code.getBytes(StandardCharsets.UTF_8));
        
        List<String> command = new ArrayList<>();
        command.add("docker");
        command.add("run");
        command.add("--rm");
        command.add("-i"); // Keep stdin open to pass input
        command.add("--net=none"); // Disable network access for security
        
        // Resource constraints
        command.add("--memory=256m");
        command.add("--cpus=0.5");

        // Language-specific command configurations
        switch (language) {
            case PYTHON:
                command.add("python:3.11-slim");
                command.add("sh");
                command.add("-c");
                command.add("echo '" + base64Code + "' | base64 -d > solution.py && python solution.py");
                break;
            case JS:
                command.add("node:20-alpine");
                command.add("sh");
                command.add("-c");
                command.add("echo '" + base64Code + "' | base64 -d > solution.js && node solution.js");
                break;
            case JAVA:
                command.add("openjdk:21-slim");
                command.add("sh");
                command.add("-c");
                command.add("echo '" + base64Code + "' | base64 -d > Solution.java && javac Solution.java && java Solution");
                break;
            case CPP:
                command.add("gcc:13");
                command.add("sh");
                command.add("-c");
                command.add("echo '" + base64Code + "' | base64 -d > solution.cpp && g++ solution.cpp -o solution && ./solution");
                break;
            default:
                throw new IllegalArgumentException("Unsupported programming language: " + language);
        }

        try {
            ProcessBuilder processBuilder = new ProcessBuilder(command);
            Process process = processBuilder.start();

            // Write the test case input to the container's stdin
            if (input != null && !input.isEmpty()) {
                try (OutputStream os = process.getOutputStream()) {
                    os.write(input.getBytes(StandardCharsets.UTF_8));
                    os.flush();
                }
            } else {
                // If there's no input, close the output stream to notify EOF
                process.getOutputStream().close();
            }

            // Read stdout and stderr asynchronously to prevent blocking/deadlock
            StringBuilder stdout = new StringBuilder();
            StringBuilder stderr = new StringBuilder();

            Thread outThread = new Thread(() -> readStream(process.getInputStream(), stdout));
            Thread errThread = new Thread(() -> readStream(process.getErrorStream(), stderr));

            outThread.start();
            errThread.start();

            // Wait for execution with timeout
            boolean finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);

            if (!finished) {
                log.warn("Sandbox process timed out. Terminating container...");
                process.destroyForcibly();
                outThread.interrupt();
                errThread.interrupt();
                return ExecutionResult.builder()
                        .output("")
                        .error("Execution Timeout Limit Exceeded (" + timeoutSeconds + "s)")
                        .exitCode(-1)
                        .isTimeout(true)
                        .build();
            }

            outThread.join(500);
            errThread.join(500);

            return ExecutionResult.builder()
                    .output(stdout.toString().trim())
                    .error(stderr.toString().trim())
                    .exitCode(process.exitValue())
                    .isTimeout(false)
                    .build();

        } catch (Exception e) {
            log.error("Failed to run sandbox container execution", e);
            return ExecutionResult.builder()
                    .output("")
                    .error("Sandbox Execution Error: " + e.getMessage())
                    .exitCode(1)
                    .isTimeout(false)
                    .build();
        }
    }

    private void readStream(java.io.InputStream is, StringBuilder sb) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append("\n");
            }
        } catch (Exception e) {
            // Ignore error on close/interrupt
        }
    }
}
