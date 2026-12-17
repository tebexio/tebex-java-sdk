package io.tebex.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.sun.net.httpserver.HttpServer;
import io.tebex.requirements.Requirement;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Requirement tests for TBX_079: the API clients the SDK creates name the SDK and
 * its build version in the User-Agent of every request, so Tebex can tell SDK
 * traffic, and which release sent it, apart from everything else.
 *
 * <p>The expected version comes from the build itself (the {@code tbx.version}
 * system property set in {@code tbx/build.gradle.kts}), not from the SDK, so a
 * stale or hard-coded version in the SDK fails here.
 */
class UserAgentTest {

    /** Every request the stub answers fails, so only the request headers matter. */
    private static final int FAILURE_STATUS = 500;

    private HttpServer server;
    private String baseUrl;
    private final List<String> userAgents = new CopyOnWriteArrayList<>();

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", exchange -> {
            userAgents.add(String.valueOf(exchange.getRequestHeaders().getFirst("User-Agent")));
            exchange.sendResponseHeaders(FAILURE_STATUS, -1);
            exchange.close();
        });
        server.start();
        baseUrl = "http://localhost:" + server.getAddress().getPort();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    /**
     * Returns the User-Agent the build says the SDK must send.
     *
     * @return {@code Tebex-Java-SDK/} followed by the build version
     */
    private static String expectedUserAgent() {
        String version = System.getProperty("tbx.version");
        assertNotNull(version, "the build must pass tbx.version to the test JVM");
        return "Tebex-Java-SDK/" + version;
    }

    /**
     * Runs a request whose outcome does not matter, only that it was sent.
     *
     * @param request the request to run
     */
    private static void attempt(ThrowingRunnable request) {
        try {
            request.run();
        } catch (Exception expected) {
            // The stub always fails; the header has already been captured.
        }
    }

    /** A request that may throw a checked exception. */
    private interface ThrowingRunnable {
        /**
         * Runs the request.
         *
         * @throws Exception whatever the request throws
         */
        void run() throws Exception;
    }

    @Test
    @Requirement("TBX_079")
    @DisplayName("TBX_079: plugin api requests name the sdk and its build version")
    void pluginApiSendsUserAgent() {
        PluginApi api = new PluginApi(baseUrl);

        attempt(() -> api.getServerInformation("secret").join());
        attempt(() -> api.checkForUpdate("bukkit", "1.0.0").join());

        assertEquals(2, userAgents.size());
        for (String userAgent : userAgents) {
            assertEquals(expectedUserAgent(), userAgent);
        }
    }

    @Test
    @Requirement("TBX_079")
    @DisplayName("TBX_079: headless api clients the sdk creates name the sdk and its build version")
    void headlessApiSendsUserAgent() {
        HeadlessApi untokened = new HeadlessApi();
        untokened.client.setBasePath(baseUrl);
        HeadlessApi tokened = new HeadlessApi("public-token");
        tokened.client.setBasePath(baseUrl);

        attempt(() -> untokened.Headless.getWebstore());
        attempt(() -> tokened.Headless.getWebstore());

        assertEquals(2, userAgents.size());
        for (String userAgent : userAgents) {
            assertEquals(expectedUserAgent(), userAgent);
        }
    }

    @Test
    @Requirement("TBX_079")
    @DisplayName("TBX_079: checkout api clients the sdk creates name the sdk and its build version")
    void checkoutApiSendsUserAgent() {
        CheckoutApi checkout = new CheckoutApi();
        checkout.client.setBasePath(baseUrl);

        attempt(() -> checkout.Baskets.getBasketById("basket-ident"));

        assertEquals(1, userAgents.size());
        assertEquals(expectedUserAgent(), userAgents.get(0));
    }

    @Test
    @Requirement("TBX_079")
    @DisplayName("TBX_079: a client the caller supplies keeps the caller's User-Agent")
    void suppliedClientKeepsItsUserAgent() {
        HeadlessApi headless = new HeadlessApi(new io.tebex.headless.invoker.ApiClient()
                .setBasePath(baseUrl).setUserAgent("Custom-Host/1.0"));
        CheckoutApi checkout = new CheckoutApi(new io.tebex.checkout.invoker.ApiClient()
                .setBasePath(baseUrl).setUserAgent("Custom-Host/1.0"));

        attempt(() -> headless.Headless.getWebstore());
        attempt(() -> checkout.Baskets.getBasketById("basket-ident"));

        assertEquals(2, userAgents.size());
        for (String userAgent : userAgents) {
            assertEquals("Custom-Host/1.0", userAgent, "the sdk only names itself on clients it creates");
        }
    }
}
