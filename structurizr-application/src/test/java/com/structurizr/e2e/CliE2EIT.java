package com.structurizr.e2e;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static com.structurizr.e2e.E2ESupport.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Drives the packaged WAR's command line exactly as a user would
 * ({@code java -jar structurizr.war <command> ...}) against the sample workspace template.
 */
class CliE2EIT {

    private static Path workspaceDir;
    private static Path dsl;

    @BeforeAll
    static void setUp() throws Exception {
        workspaceDir = copyOfSampleWorkspace();
        dsl = workspaceDir.resolve("workspace.dsl");
    }

    @Test
    void version() throws Exception {
        Result result = runCli(workspaceDir, "version");
        assertEquals(0, result.exitCode(), result.output());
        assertTrue(result.output().contains("Structurizr"), result.output());
    }

    @Test
    void help_listsCommands() throws Exception {
        Result result = runCli(workspaceDir, "help");
        assertEquals(0, result.exitCode(), result.output());
        for (String command : new String[] { "local", "server", "playground", "mcp", "export", "validate", "inspect" }) {
            assertTrue(result.output().contains(command), "missing command " + command + ": " + result.output());
        }
    }

    @Test
    void unknownCommand_failsWithNonZeroExit() throws Exception {
        Result result = runCli(workspaceDir, "no-such-command");
        assertNotEquals(0, result.exitCode());
        assertTrue(result.output().contains("Unknown command"), result.output());
    }

    @Test
    void validate_sampleWorkspace() throws Exception {
        Result result = runCli(workspaceDir, "validate", "-workspace", dsl.toString());
        assertEquals(0, result.exitCode(), result.output());
    }

    @Test
    void validate_rejectsBrokenDsl() throws Exception {
        Path broken = Files.createTempFile("broken", ".dsl");
        Files.writeString(broken, "workspace {\n  model {\n    a = person \"A\"\n    a -> b \"uses\"\n  }\n}\n");
        Result result = runCli(workspaceDir, "validate", "-workspace", broken.toString());
        assertNotEquals(0, result.exitCode(), result.output());
    }

    @Test
    void inspect_sampleWorkspace() throws Exception {
        Result result = runCli(workspaceDir, "inspect", "-workspace", dsl.toString());
        assertEquals(0, result.exitCode(), result.output());
    }

    @Test
    void export_json() throws Exception {
        Path out = Files.createTempDirectory("export-json");
        Result result = runCli(workspaceDir, "export", "-workspace", dsl.toString(), "-format", "json", "-output", out.toString());
        assertEquals(0, result.exitCode(), result.output());
        assertFalse(filesWithSuffix(out, ".json").isEmpty(), result.output());
    }

    @Test
    void export_plantuml() throws Exception {
        Path out = Files.createTempDirectory("export-puml");
        Result result = runCli(workspaceDir, "export", "-workspace", dsl.toString(), "-format", "plantuml", "-output", out.toString());
        assertEquals(0, result.exitCode(), result.output());
        assertTrue(filesWithSuffix(out, ".puml").size() >= 3, result.output());
    }

    @Test
    void export_mermaid() throws Exception {
        Path out = Files.createTempDirectory("export-mermaid");
        Result result = runCli(workspaceDir, "export", "-workspace", dsl.toString(), "-format", "mermaid", "-output", out.toString());
        assertEquals(0, result.exitCode(), result.output());
        assertTrue(filesWithSuffix(out, ".mmd").size() >= 3, result.output());
    }

    @Test
    void export_staticSite() throws Exception {
        Path out = Files.createTempDirectory("export-static");
        Result result = runCli(workspaceDir, "export", "-workspace", dsl.toString(), "-format", "static", "-output", out.toString());
        assertEquals(0, result.exitCode(), result.output());
        assertTrue(Files.exists(out.resolve("index.html")), result.output());
    }

}
