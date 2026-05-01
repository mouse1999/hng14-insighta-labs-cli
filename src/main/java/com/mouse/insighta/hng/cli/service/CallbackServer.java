package com.mouse.insighta.hng.cli.service;

import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

@Slf4j
public class CallbackServer {

    private static final int START_PORT = 8080;
    private static final int END_PORT = 8090;
    private static final int SHUTDOWN_DELAY_MS = 500; // Reduced from 1000ms

    private HttpServer server;
    @Getter
    private int port;
    private CompletableFuture<CallbackData> future;
    private boolean isCompleted = false;

    public CallbackServer() {
        this.future = new CompletableFuture<>();
    }

    /**
     * Start the callback server on an available port
     */
    public void start(String expectedState, String codeVerifier) throws IOException {
        // Find available port more efficiently
        port = findAvailablePort(START_PORT, END_PORT);

        if (port == -1) {
            throw new IOException("Could not find an available port in range " + START_PORT + "-" + END_PORT);
        }

        server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/callback", new CallbackHandler(expectedState, codeVerifier));
        server.setExecutor(null); // Use default executor
        server.start();

        log.debug("Callback server started on port {}", port);
    }

    /**
     * Find an available port in the given range
     */
    private int findAvailablePort(int startPort, int endPort) {
        for (int port = startPort; port <= endPort; port++) {
            try {
                HttpServer testServer = HttpServer.create(new InetSocketAddress(port), 0);
                testServer.stop(0);
                return port; // Port is available
            } catch (IOException e) {
                log.debug("Port {} is in use, trying next...", port);
                // Port is in use, continue to next port
            }
        }
        return -1; // No available port found
    }

    /**
     * Stop the callback server gracefully
     */
    public void stop() {
        if (server != null && !isCompleted) {
            isCompleted = true;
            // Give any in-flight request time to complete
            server.stop(SHUTDOWN_DELAY_MS);
            log.debug("Callback server stopped");
        }
    }

    /**
     * Wait for the callback with timeout
     */
    public CallbackData waitForCallback(long timeoutSeconds) throws Exception {
        try {
            return future.get(timeoutSeconds, TimeUnit.SECONDS);
        } catch (java.util.concurrent.TimeoutException e) {
            log.error("Callback timeout after {} seconds", timeoutSeconds);
            stop();
            throw new RuntimeException("Login timeout. Please try again.");
        } catch (Exception e) {
            log.error("Callback failed: {}", e.getMessage());
            stop();
            throw e;
        }
    }

    /**
     * Check if callback has been received
     */
    public boolean isCallbackReceived() {
        return future.isDone();
    }

    private class CallbackHandler implements HttpHandler {
        private final String expectedState;
        private final String codeVerifier;

        public CallbackHandler(String expectedState, String codeVerifier) {
            this.expectedState = expectedState;
            this.codeVerifier = codeVerifier;
        }

        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String query = exchange.getRequestURI().getQuery();
            log.debug("Callback received with query: {}", query);

            Map<String, String> params = parseQuery(query);

            String code = params.get("code");
            String state = params.get("state");
            String error = params.get("error");

            // Handle GitHub error
            if (error != null) {
                String errorMsg = String.format("GitHub authorization error: %s", error);
                log.warn(errorMsg);
                sendResponse(exchange, createErrorHtml("GitHub Error", errorMsg));
                future.completeExceptionally(new Exception(errorMsg));
                return;
            }

            // Validate required parameters
            if (code == null || code.isBlank()) {
                String errorMsg = "Authorization code missing from callback";
                log.warn(errorMsg);
                sendResponse(exchange, createErrorHtml("Missing Parameter", errorMsg));
                future.completeExceptionally(new Exception(errorMsg));
                return;
            }

            if (state == null || state.isBlank()) {
                String errorMsg = "State parameter missing from callback";
                log.warn(errorMsg);
                sendResponse(exchange, createErrorHtml("Missing Parameter", errorMsg));
                future.completeExceptionally(new Exception(errorMsg));
                return;
            }

            // Validate state for CSRF protection
            if (!expectedState.equals(state)) {
                String errorMsg = "Security error: State mismatch - possible CSRF attack";
                log.warn(errorMsg);
                sendResponse(exchange, createErrorHtml("Security Error", errorMsg));
                future.completeExceptionally(new Exception(errorMsg));
                return;
            }

            // Success - complete the future
            log.debug("Callback validation successful, completing future");
            CallbackData data = new CallbackData(code, state, codeVerifier);
            sendResponse(exchange, createSuccessHtml());
            future.complete(data);

            // Stop server after callback (with delay to ensure response is sent)
            new Thread(() -> {
                try {
                    Thread.sleep(SHUTDOWN_DELAY_MS);
                    stop();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    log.debug("Server shutdown thread interrupted");
                }
            }).start();
        }

        /**
         * Parse query string into key-value pairs
         */
        private Map<String, String> parseQuery(String query) {
            Map<String, String> params = new HashMap<>();
            if (query == null || query.isBlank()) {
                return params;
            }

            String[] pairs = query.split("&");
            for (String pair : pairs) {
                String[] keyValue = pair.split("=", 2); // Split only on first equals
                String key = URLDecoder.decode(keyValue[0], StandardCharsets.UTF_8);
                String value = keyValue.length > 1 ?
                        URLDecoder.decode(keyValue[1], StandardCharsets.UTF_8) : "";
                params.put(key, value);
            }
            return params;
        }

        /**
         * Send HTTP response
         */
        private void sendResponse(HttpExchange exchange, String response) throws IOException {
            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
            byte[] responseBytes = response.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, responseBytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(responseBytes);
            }
        }

        /**
         * Create success HTML page
         */
        private String createSuccessHtml() {
            return "<!DOCTYPE html>\n" +
                    "<html>\n" +
                    "<head>\n" +
                    "  <meta charset=\"UTF-8\">\n" +
                    "  <title>Login Successful</title>\n" +
                    "  <style>\n" +
                    "    body { font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Arial, sans-serif; text-align: center; padding: 50px; }\n" +
                    "    .success { color: #28a745; }\n" +
                    "    .container { max-width: 500px; margin: 0 auto; }\n" +
                    "    button { margin-top: 20px; padding: 10px 20px; font-size: 16px; cursor: pointer; }\n" +
                    "  </style>\n" +
                    "</head>\n" +
                    "<body>\n" +
                    "  <div class='container'>\n" +
                    "    <h1 class='success'>✅ Login Successful!</h1>\n" +
                    "    <p>You have successfully authenticated with Insighta.</p>\n" +
                    "    <p>You can close this window and return to the terminal.</p>\n" +
                    "    <button onclick='window.close()'>Close Window</button>\n" +
                    "  </div>\n" +
                    "  <script>setTimeout(() => window.close(), 3000);</script>\n" +
                    "</body>\n" +
                    "</html>";
        }

        /**
         * Create error HTML page
         */
        private String createErrorHtml(String title, String error) {
            return "<!DOCTYPE html>\n" +
                    "<html>\n" +
                    "<head>\n" +
                    "  <meta charset=\"UTF-8\">\n" +
                    "  <title>Login Failed</title>\n" +
                    "  <style>\n" +
                    "    body { font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Arial, sans-serif; text-align: center; padding: 50px; }\n" +
                    "    .error { color: #dc3545; }\n" +
                    "    .container { max-width: 500px; margin: 0 auto; }\n" +
                    "    button { margin-top: 20px; padding: 10px 20px; font-size: 16px; cursor: pointer; }\n" +
                    "  </style>\n" +
                    "</head>\n" +
                    "<body>\n" +
                    "  <div class='container'>\n" +
                    "    <h1 class='error'>❌ " + title + "</h1>\n" +
                    "    <p>" + escapeHtml(error) + "</p>\n" +
                    "    <p>Please close this window and try again.</p>\n" +
                    "    <button onclick='window.close()'>Close Window</button>\n" +
                    "  </div>\n" +
                    "</body>\n" +
                    "</html>";
        }

        /**
         * Escape HTML special characters to prevent XSS
         */
        private String escapeHtml(String text) {
            if (text == null) return "";
            return text
                    .replace("&", "&amp;")
                    .replace("<", "&lt;")
                    .replace(">", "&gt;")
                    .replace("\"", "&quot;")
                    .replace("'", "&#39;");
        }
    }

    /**
     * Record to hold callback data
     */
    public record CallbackData(String code, String state, String codeVerifier) {}
}