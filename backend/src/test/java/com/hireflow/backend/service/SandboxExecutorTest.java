package com.hireflow.backend.service;

import com.hireflow.backend.domain.SubmissionLanguage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(DockerAvailableCondition.class)
class SandboxExecutorTest {

    private SandboxExecutor sandboxExecutor;

    @BeforeEach
    void setUp() {
        sandboxExecutor = new SandboxExecutor();
    }

    @Test
    void execute_Python_Success() {
        // Arrange
        String code = "x = int(input())\ny = int(input())\nprint(f'Sum is {x + y}')";
        String input = "5\n7\n";

        // Act
        ExecutionResult result = sandboxExecutor.execute(code, SubmissionLanguage.PYTHON, input, 5);

        // Assert
        assertNotNull(result);
        assertEquals(0, result.getExitCode());
        assertEquals("Sum is 12", result.getOutput().trim());
        assertFalse(result.isTimeout());
        assertTrue(result.getError().isEmpty());
    }

    @Test
    void execute_Python_SyntaxError() {
        // Arrange
        String code = "print('hello' "; // Missing closing parenthesis

        // Act
        ExecutionResult result = sandboxExecutor.execute(code, SubmissionLanguage.PYTHON, "", 5);

        // Assert
        assertNotNull(result);
        assertNotEquals(0, result.getExitCode());
        assertFalse(result.isTimeout());
        assertFalse(result.getError().isEmpty()); // Stderr captures syntax error logs
    }

    @Test
    void execute_InfiniteLoop_TimeoutEnforced() {
        // Arrange - Python infinite loop
        String code = "import time\nwhile True:\n    time.sleep(0.1)";

        // Act - Run with 2-second timeout
        ExecutionResult result = sandboxExecutor.execute(code, SubmissionLanguage.PYTHON, "", 2);

        // Assert
        assertNotNull(result);
        assertTrue(result.isTimeout());
        assertEquals(-1, result.getExitCode());
        assertTrue(result.getError().contains("Timeout Limit Exceeded"));
    }

    @Test
    void execute_NetworkAccess_Blocked() {
        // Arrange - Try downloading a webpage in Python
        String code = "import urllib.request\ntry:\n    urllib.request.urlopen('http://example.com', timeout=2)\n    print('SUCCESS')\nexcept Exception as e:\n    print('BLOCKED:', type(e).__name__)\n";

        // Act
        ExecutionResult result = sandboxExecutor.execute(code, SubmissionLanguage.PYTHON, "", 5);

        // Assert
        assertNotNull(result);
        assertEquals(0, result.getExitCode());
        // Since --net=none is set, the request should fail instantly (URLError)
        assertTrue(result.getOutput().contains("BLOCKED: URLError"));
    }

    @Test
    void execute_MemoryExhaustion_LimitEnforced() {
        // Arrange - Allocate a massive array to trigger OOM in JS/Node (limit 256m)
        String code = "let arr = [];\nwhile(true) {\n    arr.push(new Array(1000000).fill('leak'));\n}";

        // Act - Run with 5-second timeout
        ExecutionResult result = sandboxExecutor.execute(code, SubmissionLanguage.JS, "", 5);

        // Assert
        assertNotNull(result);
        // Exiting with non-zero exit code due to OOM process kill (usually exit code 137)
        assertNotEquals(0, result.getExitCode());
    }

    @Test
    void execute_Java_Success() {
        // Arrange
        String code = 
            "import java.util.Scanner;\n" +
            "public class Solution {\n" +
            "    public static void main(String[] args) {\n" +
            "        Scanner sc = new Scanner(System.in);\n" +
            "        int a = sc.nextInt();\n" +
            "        int b = sc.nextInt();\n" +
            "        System.out.println(\"Result: \" + (a * b));\n" +
            "    }\n" +
            "}";
        String input = "4\n6\n";

        // Act
        ExecutionResult result = sandboxExecutor.execute(code, SubmissionLanguage.JAVA, input, 10);

        // Assert
        assertNotNull(result);
        assertEquals(0, result.getExitCode());
        assertEquals("Result: 24", result.getOutput().trim());
        assertFalse(result.isTimeout());
    }
}
