package com.structurizr.e2e;

import com.microsoft.playwright.*;
import com.microsoft.playwright.options.LoadState;
import com.microsoft.playwright.options.WaitForSelectorState;
import org.junit.jupiter.api.*;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static com.structurizr.e2e.E2ESupport.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Starts the packaged WAR in "local" mode against a copy of the sample workspace template
 * ({@code structurizr-workspace/structurizr-ws}), then drives the UI with a headless browser.
 * Every page visited is captured to {@code docs/screenshots/LocalServerE2EIT/} so the README
 * always reflects what the current build actually renders.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class LocalServerE2EIT {

    private static final Path SCREENSHOTS = SCREENSHOT_ROOT.resolve(LocalServerE2EIT.class.getSimpleName());
    private static final Duration STARTUP_TIMEOUT = Duration.ofMinutes(3);

    private static Process server;
    private static Path serverLog;
    private static String baseUrl;
    private static Playwright playwright;
    private static Browser browser;
    private static BrowserContext context;

    private Page page;

    @BeforeAll
    static void startServer() throws Exception {
        Path workspaceDir = copyOfSampleWorkspace();
        int port = freePort();
        baseUrl = "http://localhost:" + port;

        List<String> command = javaCommand();
        command.add("-Dserver.port=" + port);
        command.add("-jar");
        command.add(war().toString());
        command.add("local");
        command.add(workspaceDir.toString());

        serverLog = Files.createTempFile("structurizr-local", ".log");
        server = new ProcessBuilder(command)
                .directory(workspaceDir.toFile())
                .redirectErrorStream(true)
                .redirectOutput(serverLog.toFile())
                .start();

        awaitHealthy();

        Files.createDirectories(SCREENSHOTS);
        playwright = Playwright.create();
        browser = launchChromium(playwright);
        context = browser.newContext(new Browser.NewContextOptions().setViewportSize(1440, 900));
    }

    private static void awaitHealthy() throws Exception {
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        long deadline = System.nanoTime() + STARTUP_TIMEOUT.toNanos();
        while (System.nanoTime() < deadline) {
            if (!server.isAlive()) {
                fail("structurizr local exited early:\n" + Files.readString(serverLog));
            }
            try {
                HttpResponse<String> response = http.send(
                        HttpRequest.newBuilder(URI.create(baseUrl + "/health")).GET().build(),
                        HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() == 200) {
                    return;
                }
            } catch (java.io.IOException notYetListening) {
                // keep polling
            }
            Thread.sleep(1000);
        }
        fail("structurizr local did not become healthy within " + STARTUP_TIMEOUT + ":\n" + Files.readString(serverLog));
    }

    @AfterAll
    static void stopServer() throws Exception {
        if (context != null) context.close();
        if (browser != null) browser.close();
        if (playwright != null) playwright.close();
        if (server != null) {
            server.destroy();
            if (!server.waitFor(20, TimeUnit.SECONDS)) {
                server.destroyForcibly();
            }
        }
    }

    @BeforeEach
    void openPage() {
        page = context.newPage();
        page.setDefaultTimeout(30_000);
    }

    @AfterEach
    void closePage() {
        page.close();
    }

    private Response visit(String path) {
        Response response = page.navigate(baseUrl + path);
        try {
            page.waitForLoadState(LoadState.NETWORKIDLE, new Page.WaitForLoadStateOptions().setTimeout(10_000));
        } catch (PlaywrightException pageKeepsPolling) {
            // local mode polls for workspace changes, so the network may never be fully idle
        }
        return response;
    }

    private void screenshot(String name) {
        page.screenshot(new Page.ScreenshotOptions().setPath(SCREENSHOTS.resolve(name + ".png")));
    }

    @Test
    @Order(1)
    void health() throws Exception {
        HttpResponse<String> response = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create(baseUrl + "/health")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
    }

    @Test
    @Order(2)
    void homePage() {
        Response response = visit("/");
        assertTrue(response.ok(), "status " + response.status());
        assertTrue(page.content().contains("Content Scheduling System"), "workspace name not rendered on home page");
        screenshot("01-home");
    }

    @Test
    @Order(3)
    void diagrams() {
        Response response = visit("/workspace/1/diagrams");
        assertTrue(response.ok(), "status " + response.status());
        page.waitForSelector("#diagram svg, #diagram .joint-paper svg, svg.joint-paper",
                new Page.WaitForSelectorOptions().setState(WaitForSelectorState.ATTACHED).setTimeout(60_000));
        page.waitForTimeout(1500); // let auto-layout / animation settle
        screenshot("02-diagrams");
    }

    @Test
    @Order(4)
    void containerDiagram() {
        Response response = visit("/workspace/1/diagrams#Containers");
        assertTrue(response.ok(), "status " + response.status());
        page.waitForSelector("#diagram svg, svg.joint-paper",
                new Page.WaitForSelectorOptions().setState(WaitForSelectorState.ATTACHED).setTimeout(60_000));
        page.waitForTimeout(1500);
        screenshot("03-container-diagram");
    }

    @Test
    @Order(5)
    void documentation() {
        Response response = visit("/workspace/1/documentation");
        assertTrue(response.ok(), "status " + response.status());
        screenshot("04-documentation");
    }

    @Test
    @Order(6)
    void decisions() {
        Response response = visit("/workspace/1/decisions");
        assertTrue(response.ok(), "status " + response.status());
        screenshot("05-decisions");
    }

    @Test
    @Order(7)
    void explore() {
        Response response = visit("/workspace/1/explore/tree");
        assertTrue(response.ok(), "status " + response.status());
        screenshot("06-explore-tree");
    }

    @Test
    @Order(8)
    void inspections() {
        Response response = visit("/workspace/1/inspections");
        assertTrue(response.ok(), "status " + response.status());
        screenshot("07-inspections");
    }

    @Test
    @Order(9)
    void dslSource() {
        Response response = visit("/workspace/1/dsl");
        assertTrue(response.ok(), "status " + response.status());
        assertTrue(page.content().contains("workspace"), "DSL source not served");
    }

    @Test
    @Order(10)
    void jsonApi() {
        Response response = visit("/workspace/1/json");
        assertTrue(response.ok(), "status " + response.status());
        assertTrue(page.content().contains("Content Scheduling System"));
    }

    @Test
    @Order(11)
    void unknownWorkspaceIsHandled() {
        Response response = visit("/workspace/999/diagrams");
        assertNotEquals(500, response.status(), "unknown workspace should not be a server error");
    }

}
