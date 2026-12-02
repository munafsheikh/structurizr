package com.structurizr.e2e;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Playwright;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ServerSocket;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Shared helpers for the black-box end-to-end tests. These run against the packaged
 * Structurizr WAR (the same artifact that ships in the Docker image), via maven-failsafe:
 *
 * <pre>mvn -pl structurizr-application -am -Pe2e verify</pre>
 */
final class E2ESupport {

    static final Path MODULE_DIR = Path.of("").toAbsolutePath();
    static final Path REPO_ROOT = MODULE_DIR.getParent();
    static final Path SAMPLE_WORKSPACE = REPO_ROOT.resolve("structurizr-workspace/structurizr-ws");
    static final Path SCREENSHOT_ROOT = REPO_ROOT.resolve("docs/screenshots");

    private E2ESupport() {
    }

    static Path war() {
        String war = System.getProperty("structurizr.war");
        if (war == null || war.isBlank()) {
            throw new IllegalStateException("structurizr.war system property not set (run via -Pe2e verify)");
        }
        Path path = Path.of(war);
        if (!Files.isRegularFile(path)) {
            throw new IllegalStateException("WAR not found: " + path);
        }
        return path;
    }

    static List<String> javaCommand() {
        List<String> command = new ArrayList<>();
        command.add(Path.of(System.getProperty("java.home"), "bin", "java").toString());
        command.add("--enable-native-access=ALL-UNNAMED");
        command.add("-Dio.netty.noUnsafe=true");
        return command;
    }

    record Result(int exitCode, String output) {
    }

    static Result runCli(Path workingDir, String... args) throws Exception {
        List<String> command = javaCommand();
        command.add("-jar");
        command.add(war().toString());
        command.addAll(List.of(args));

        Path log = Files.createTempFile("structurizr-cli", ".log");
        Process process = new ProcessBuilder(command)
                .directory(workingDir.toFile())
                .redirectErrorStream(true)
                .redirectOutput(log.toFile())
                .start();
        if (!process.waitFor(5, TimeUnit.MINUTES)) {
            process.destroyForcibly();
            throw new IllegalStateException("Timed out: " + String.join(" ", args));
        }
        return new Result(process.exitValue(), Files.readString(log));
    }

    static int freePort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0)) {
            socket.setReuseAddress(true);
            return socket.getLocalPort();
        }
    }

    static Path copyOfSampleWorkspace() throws IOException {
        Path target = Files.createTempDirectory("structurizr-e2e-ws");
        copyDirectory(SAMPLE_WORKSPACE, target);
        return target;
    }

    static void copyDirectory(Path source, Path target) throws IOException {
        Files.walkFileTree(source, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                Files.createDirectories(target.resolve(source.relativize(dir).toString()));
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                Files.copy(file, target.resolve(source.relativize(file).toString()), StandardCopyOption.REPLACE_EXISTING);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    static List<File> filesWithSuffix(Path dir, String suffix) {
        try (var stream = Files.walk(dir)) {
            return stream.filter(p -> p.toString().endsWith(suffix)).map(Path::toFile).toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Launches Chromium. Honours PLAYWRIGHT_CHROMIUM_EXECUTABLE_PATH for environments with a
     * pre-installed browser; otherwise Playwright uses (and if needed downloads) its own build.
     */
    static Browser launchChromium(Playwright playwright) {
        BrowserType.LaunchOptions options = new BrowserType.LaunchOptions().setHeadless(true);
        String executable = System.getenv("PLAYWRIGHT_CHROMIUM_EXECUTABLE_PATH");
        if (executable != null && !executable.isBlank()) {
            options.setExecutablePath(Path.of(executable));
        }
        return playwright.chromium().launch(options);
    }

}
