package pzmod.floppyfabrics;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Release rule: a normal session leaves console.txt clean. The mod prints its version line, one status line per world
 * and warnings/errors; every other diagnostic goes through {@code FloppyFabrics.debug} (verbose, off by default).
 * Adding an always-on line means adding it to the allow-list below on purpose.
 */
class ConsoleOutputTest {
    private static final Path JAVA = Path.of("src/main/java/pzmod/floppyfabrics");
    private static final Path LUA = Path.of(System.getProperty("floppyfabrics.modDir", "../mod"), "42", "media", "lua");

    /** file:method → why it may print always. */
    private static final Set<String> ALWAYS = Set.of(
            "Main.java:main",                // version line, once per launch
            "LuaApi.java:status",            // per-world status line for bug reports, and the console command
            "LuaApi.java:wind",              // console command: the user asked for it
            "LuaApi.java:garmentStatus");    // console command (dev)

    private static final Pattern METHOD = Pattern.compile(
            "^\\s*(?:public|private|protected|static|final|synchronized|\\s)+[\\w<>\\[\\], ?]+\\s+(\\w+)\\s*\\([^;]*$");

    @Test
    void javaPrintsOnlyThroughTheLogHelpers() throws IOException {
        List<String> bad = new ArrayList<>();
        try (Stream<Path> files = Files.walk(JAVA)) {
            for (Path f : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                String name = f.getFileName().toString();
                String method = "?";
                int n = 0;
                for (String line : Files.readAllLines(f, StandardCharsets.UTF_8)) {
                    n++;
                    Matcher m = METHOD.matcher(line);
                    if (m.find() && !line.contains(" new ") && !line.trim().startsWith("return")) method = m.group(1);
                    String code = line.replaceAll("//.*", "");
                    if ((code.contains("System.out") || code.contains("System.err") || code.contains("printStackTrace"))
                            && !name.equals("FloppyFabrics.java"))
                        bad.add(name + ":" + n + " prints directly: " + line.trim());
                    if (code.contains("FloppyFabrics.log(") && !ALWAYS.contains(name + ":" + method))
                        bad.add(name + ":" + n + " (" + method + ") always prints; use FloppyFabrics.debug: " + line.trim());
                }
            }
        }
        assertEquals(List.of(), bad);
    }

    @Test
    void luaPrintsOnlyFailures() throws IOException {
        List<String> bad = new ArrayList<>();
        try (Stream<Path> files = Files.walk(LUA)) {
            for (Path f : files.filter(p -> p.toString().endsWith(".lua")).toList()) {
                int n = 0;
                for (String line : Files.readAllLines(f, StandardCharsets.UTF_8)) {
                    n++;
                    String code = line.replaceAll("--.*", "");
                    if (code.matches(".*\\bprint\\s*\\(.*") && !code.contains(" failed: "))
                        bad.add(f.getFileName() + ":" + n + ": " + line.trim());
                }
            }
        }
        assertEquals(List.of(), bad);
    }
}
