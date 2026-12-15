package com.interviewprephub.backend.util;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Runs untrusted user code (and its compile step).
 *
 * On Linux (the Docker image used on Render) every command goes through /usr/local/bin/run-sandboxed,
 * which starts it in its own session as the unprivileged "coderunner" user, with an empty environment
 * and limits on memory, processes, open files, file size and CPU time. The work directory is handed to
 * that user, the Spring process itself stays out of its reach, and on timeout the whole process group
 * is killed, plus any coderunner process that outlived its run.
 *
 * If the sandbox script is missing on Linux, code execution is refused (fail closed) unless
 * CODING_SANDBOX=off is set. On Windows (local development only) commands run directly, but still
 * with an empty environment.
 */
@Component
public class SandboxRunner {

    private static final Logger log = LoggerFactory.getLogger(SandboxRunner.class);

    public static final boolean IS_WINDOWS =
            System.getProperty("os.name", "").toLowerCase().contains("win");

    private static final Path SANDBOX_SCRIPT = Path.of("/usr/local/bin/run-sandboxed");
    private static final String SANDBOX_USER = "coderunner";
    /** Most output kept from one run; anything past this is read and thrown away. */
    private static final int MAX_OUTPUT_BYTES = 64 * 1024;

    @Value("${coding.sandbox:auto}")
    private String sandboxMode;

    public record Result(int exitCode, String output, boolean timedOut, boolean outputTruncated) {}

    /** Thrown when code execution is not allowed on this server. */
    public static class SandboxUnavailableException extends RuntimeException {
        public SandboxUnavailableException(String message) { super(message); }
    }

    private boolean useSandbox() {
        if (IS_WINDOWS || "off".equalsIgnoreCase(sandboxMode)) {
            return false;
        }
        if (!Files.isExecutable(SANDBOX_SCRIPT)) {
            throw new SandboxUnavailableException(
                    "Code execution is disabled on this server because the sandbox is not installed.");
        }
        return true;
    }

    /** Creates the private work directory for one execution. */
    public Path createWorkDir(Path root) throws IOException {
        Files.createDirectories(root);
        if (!IS_WINDOWS) {
            // Others may enter the root but not list it, so one run can't find another run's folder.
            runAsServer("chmod", "711", root.toString());
        }
        return Files.createTempDirectory(root, "codeexec_");
    }

    /** Hands the work directory, with the files written into it, over to the sandbox user. */
    public void handOver(Path workDir) throws IOException {
        if (useSandbox()) {
            runAsServer("chown", "-R", SANDBOX_USER + ":" + SANDBOX_USER, workDir.toString());
            runAsServer("chmod", "700", workDir.toString());
        }
    }

    /**
     * Runs a command in workDir.
     *
     * @param memoryMb address-space limit in MB, or 0 for none (the JVM and Node reserve a lot of
     *                 virtual memory, so they are capped with their own heap flags instead)
     */
    public Result run(Path workDir, String input, long timeoutSeconds, int memoryMb, String... command)
            throws IOException, InterruptedException {
        List<String> cmd = new ArrayList<>();
        if (useSandbox()) {
            cmd.add(SANDBOX_SCRIPT.toString());
            cmd.add(String.valueOf(memoryMb));
            cmd.add(String.valueOf(timeoutSeconds + 1)); // CPU seconds
        }
        cmd.addAll(List.of(command));

        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.directory(workDir.toFile());
        pb.redirectErrorStream(true);
        Map<String, String> env = pb.environment();
        String path = env.getOrDefault("PATH", env.getOrDefault("Path", ""));
        String systemRoot = env.get("SystemRoot");
        env.clear(); // never pass the server's secrets (DB password, JWT secret, API keys) to user code
        env.put("PATH", path);
        if (systemRoot != null) env.put("SystemRoot", systemRoot); // needed by Windows programs
        env.put("HOME", IS_WINDOWS ? workDir.toString() : "/tmp");

        Process process = pb.start();
        OutputCollector collector = new OutputCollector(process.getInputStream());
        collector.start();
        try (var os = process.getOutputStream()) {
            if (input != null && !input.isEmpty()) {
                os.write(input.getBytes(StandardCharsets.UTF_8));
            }
            os.flush();
        } catch (IOException ignored) {
            // the program exited without reading its input
        }

        boolean finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);
        int exitCode = finished ? process.exitValue() : -1;
        // Always, not just on timeout: anything the program started in the background dies with it.
        killAll(process);
        process.waitFor(5, TimeUnit.SECONDS);
        collector.join(2000);
        reapLeftovers();
        return new Result(exitCode, collector.text(), !finished, collector.truncated);
    }

    /** Kills the process, its whole process group, and every descendant. */
    private void killAll(Process process) {
        long pid = process.pid();
        process.descendants().forEach(ProcessHandle::destroyForcibly);
        if (!IS_WINDOWS) {
            try {
                // The sandbox starts each run as its own session, so its pid is also the group id.
                runAsServer("kill", "-KILL", "--", "-" + pid);
            } catch (IOException ignored) {
                // group already gone
            }
        }
        process.destroyForcibly();
    }

    /** Kills any sandbox-user process that outlived its run (for example one that detached itself). */
    private void reapLeftovers() {
        if (IS_WINDOWS || !Files.isExecutable(SANDBOX_SCRIPT) || "off".equalsIgnoreCase(sandboxMode)) {
            return;
        }
        try {
            // Older than any legitimate run: compile (30s) and run (10s) timeouts plus a margin.
            new ProcessBuilder("pkill", "-KILL", "-U", SANDBOX_USER, "--older", "60")
                    .redirectErrorStream(true).start().waitFor(5, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.warn("Could not clean up leftover sandbox processes: {}", e.getMessage());
        }
    }

    private static void runAsServer(String... command) throws IOException {
        try {
            Process p = new ProcessBuilder(command).redirectErrorStream(true).start();
            p.getInputStream().readAllBytes();
            if (!p.waitFor(10, TimeUnit.SECONDS) || p.exitValue() != 0) {
                throw new IOException("Command failed: " + String.join(" ", command));
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted", e);
        }
    }

    /** Reads a process's output on its own thread, keeping at most MAX_OUTPUT_BYTES. */
    private static final class OutputCollector extends Thread {
        private final InputStream in;
        private final ByteArrayOutputStream kept = new ByteArrayOutputStream();
        private volatile boolean truncated;

        OutputCollector(InputStream in) {
            this.in = in;
            setDaemon(true);
        }

        @Override
        public void run() {
            byte[] buf = new byte[8192];
            try {
                int n;
                while ((n = in.read(buf)) != -1) {
                    int room = MAX_OUTPUT_BYTES - kept.size();
                    if (room > 0) {
                        kept.write(buf, 0, Math.min(room, n));
                    }
                    if (n > room) {
                        truncated = true; // keep draining so the program isn't blocked on a full pipe
                    }
                }
            } catch (IOException ignored) {
                // stream closed when the process was killed
            }
        }

        synchronized String text() {
            String s = kept.toString(StandardCharsets.UTF_8);
            return truncated ? s + "\n...[output truncated]" : s;
        }
    }
}
