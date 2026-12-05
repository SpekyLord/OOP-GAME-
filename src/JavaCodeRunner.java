import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/*
 * JavaCodeRunner — compiles and runs beginner Java snippets in a temporary folder.
 * Used by both the Mini Java IDE terminal in GameWindow and CodeTask grading.
 */
public class JavaCodeRunner {

    private static final int TIMEOUT_SECONDS = 2;
    private static final int MAX_OUTPUT_CHARS = 8000;
    private static final Pattern PUBLIC_CLASS_PATTERN =
            Pattern.compile("\\bpublic\\s+class\\s+([A-Za-z_][A-Za-z0-9_]*)");
    private static final Pattern ANY_CLASS_PATTERN =
            Pattern.compile("\\bclass\\s+([A-Za-z_][A-Za-z0-9_]*)");

    public static class RunResult {
        private final boolean compiled;
        private final boolean ranSuccessfully;
        private final boolean timedOut;
        private final String stdout;
        private final String errorOutput;

        public RunResult(
                boolean compiled,
                boolean ranSuccessfully,
                boolean timedOut,
                String stdout,
                String errorOutput) {
            this.compiled = compiled;
            this.ranSuccessfully = ranSuccessfully;
            this.timedOut = timedOut;
            this.stdout = stdout == null ? "" : stdout;
            this.errorOutput = errorOutput == null ? "" : errorOutput;
        }

        public boolean isCompiled() {
            return compiled;
        }

        public boolean isSuccess() {
            return compiled && ranSuccessfully && !timedOut;
        }

        public boolean isTimedOut() {
            return timedOut;
        }

        public String getStdout() {
            return stdout;
        }

        public String getErrorOutput() {
            return errorOutput;
        }
    }

    public static RunResult run(String rawCode) {
        if (rawCode == null || rawCode.isBlank()) {
            return new RunResult(false, false, false, "", "No code to run.");
        }

        String className = detectClassName(rawCode);
        String sourceCode = rawCode;
        if (className == null) {
            className = "Solution";
            sourceCode = "public class Solution {\n"
                    + "    public static void main(String[] args) {\n"
                    + rawCode + "\n"
                    + "    }\n"
                    + "}\n";
        }

        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("oop-game-code-");
            Path sourceFile = tempDir.resolve(className + ".java");
            Files.writeString(sourceFile, sourceCode, StandardCharsets.UTF_8);

            String compileErrors = compileSource(tempDir, sourceFile);
            if (!compileErrors.isEmpty()) {
                return new RunResult(false, false, false, "", compileErrors);
            }

            return executeClass(tempDir, className);
        } catch (IOException ex) {
            return new RunResult(false, false, false, "", "Runner error: " + ex.getMessage());
        } finally {
            deleteDirectoryQuietly(tempDir);
        }
    }

    public static String normalizeOutput(String text) {
        if (text == null) {
            return "";
        }
        String unified = text.replace("\r\n", "\n").replace("\r", "\n");
        String[] lines = unified.split("\n", -1);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            if (i > 0) {
                sb.append('\n');
            }
            sb.append(lines[i].replaceFirst("\\s+$", ""));
        }
        return sb.toString().replaceAll("^\n+", "").replaceAll("\n+$", "");
    }

    private static String detectClassName(String code) {
        Matcher publicMatcher = PUBLIC_CLASS_PATTERN.matcher(code);
        if (publicMatcher.find()) {
            return publicMatcher.group(1);
        }
        Matcher anyMatcher = ANY_CLASS_PATTERN.matcher(code);
        if (anyMatcher.find()) {
            return anyMatcher.group(1);
        }
        return null;
    }

    private static String compileSource(Path tempDir, Path sourceFile) throws IOException {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler != null) {
            DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
            try (StandardJavaFileManager fileManager =
                         compiler.getStandardFileManager(diagnostics, Locale.ROOT, StandardCharsets.UTF_8)) {
                Iterable<? extends JavaFileObject> units = fileManager.getJavaFileObjects(sourceFile);
                List<String> options = List.of("-encoding", "UTF-8", "-d", tempDir.toString());
                Boolean ok = compiler.getTask(null, fileManager, diagnostics, options, null, units).call();
                if (Boolean.TRUE.equals(ok)) {
                    return "";
                }
                StringBuilder errors = new StringBuilder();
                for (Diagnostic<? extends JavaFileObject> d : diagnostics.getDiagnostics()) {
                    if (d.getKind() == Diagnostic.Kind.ERROR) {
                        if (d.getLineNumber() > 0) {
                            errors.append("Line ").append(d.getLineNumber()).append(": ");
                        }
                        errors.append(d.getMessage(Locale.ROOT)).append('\n');
                    }
                }
                return errors.isEmpty() ? "Compilation failed." : errors.toString().trim();
            }
        }

        // Fallback to external javac if running on a JRE without ToolProvider compiler
        ProcessBuilder pb = new ProcessBuilder(
                resolveToolExecutable("javac"),
                "-encoding", "UTF-8",
                "-d", tempDir.toString(),
                sourceFile.toString()
        );
        try {
            Process proc = pb.start();
            StringBuilder stderr = new StringBuilder();
            Thread errReader = readStreamAsync(proc.getErrorStream(), stderr);
            boolean finished = proc.waitFor(5, TimeUnit.SECONDS);
            if (!finished) {
                proc.destroyForcibly();
                return "Compilation timed out.";
            }
            errReader.join(500);
            if (proc.exitValue() == 0) {
                return "";
            }
            return stderr.isEmpty() ? "Compilation failed." : stderr.toString().trim();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return "Compilation interrupted.";
        }
    }

    private static RunResult executeClass(Path tempDir, String className) throws IOException {
        ProcessBuilder pb = new ProcessBuilder(
                resolveToolExecutable("java"),
                "-cp", tempDir.toString(),
                className
        );
        Process process = pb.start();

        StringBuilder stdout = new StringBuilder();
        StringBuilder stderr = new StringBuilder();
        Thread outThread = readStreamAsync(process.getInputStream(), stdout);
        Thread errThread = readStreamAsync(process.getErrorStream(), stderr);

        try {
            boolean finished = process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                outThread.join(300);
                errThread.join(300);
                return new RunResult(
                        true,
                        false,
                        true,
                        stdout.toString(),
                        "Timed out after " + TIMEOUT_SECONDS + " seconds (check for an infinite loop!)."
                );
            }

            outThread.join(500);
            errThread.join(500);
            boolean ok = process.exitValue() == 0;
            return new RunResult(true, ok, false, stdout.toString(), stderr.toString().trim());
        } catch (InterruptedException ex) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
            return new RunResult(true, false, false, stdout.toString(), "Execution interrupted.");
        }
    }

    private static Thread readStreamAsync(InputStream in, StringBuilder target) {
        Thread thread = new Thread(() -> {
            byte[] buffer = new byte[1024];
            try {
                int bytesRead;
                while ((bytesRead = in.read(buffer)) != -1) {
                    if (target.length() < MAX_OUTPUT_CHARS) {
                        String chunk = new String(buffer, 0, bytesRead, StandardCharsets.UTF_8);
                        int remaining = MAX_OUTPUT_CHARS - target.length();
                        target.append(chunk, 0, Math.min(chunk.length(), remaining));
                    }
                }
            } catch (IOException ignored) {
                // Stream closed when process finishes or is destroyed.
            }
        });
        thread.setDaemon(true);
        thread.start();
        return thread;
    }

    private static String resolveToolExecutable(String toolName) {
        boolean isWindows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
        String exeName = isWindows ? toolName + ".exe" : toolName;
        Path candidate = Path.of(System.getProperty("java.home", ""), "bin", exeName);
        if (Files.isExecutable(candidate)) {
            return candidate.toString();
        }
        return toolName;
    }

    private static void deleteDirectoryQuietly(Path dir) {
        if (dir == null || !Files.exists(dir)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                }
            });
        } catch (IOException ignored) {
        }
    }
}
