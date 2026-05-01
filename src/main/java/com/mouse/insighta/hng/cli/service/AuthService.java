package com.mouse.insighta.hng.cli.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mouse.insighta.hng.cli.model.Credentials;
import com.mouse.insighta.hng.cli.utils.ConsoleFormatter;
import com.mouse.insighta.hng.cli.utils.PkceUtil;
import lombok.extern.slf4j.Slf4j;

import java.awt.Desktop;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

@Slf4j
public class AuthService {

    private static final String API_URL = System.getenv().getOrDefault("INSIGHTA_API_URL", "http://localhost:8080");
    private static final int TIMEOUT_SECONDS = Integer.parseInt(System.getenv().getOrDefault("INSIGHTA_TIMEOUT", "30"));
    private static final int CALLBACK_TIMEOUT_SECONDS = 300; // 5 minutes
    private static final int MAX_RETRIES = 3;

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(TIMEOUT_SECONDS))
            .build();

    /**
     * Complete login flow with PKCE
     */
    public static Credentials login() throws Exception {
        CallbackServer callbackServer = null;

        try {
            ConsoleFormatter.printInfo("Starting GitHub authentication...");

            // 1. Generate PKCE values
            String codeVerifier = PkceUtil.generateCodeVerifier();
            String codeChallenge = PkceUtil.deriveCodeChallenge(codeVerifier);
            String state = PkceUtil.generateState();

            log.debug("Generated PKCE - verifier: {}, challenge: {}, state: {}",
                    codeVerifier, codeChallenge, state);

            // 2. Get authorize URL from backend (with retry)
            String authorizeUrl = getAuthorizeUrlWithRetry(codeChallenge, state);

            // 3. Start callback server
            callbackServer = new CallbackServer();
            callbackServer.start(state, codeVerifier);
            ConsoleFormatter.printInfo("Starting callback server on port " + callbackServer.getPort());

            // 4. Open browser
            ConsoleFormatter.printInfo("Opening browser for GitHub authorization...");
            boolean browserOpened = openBrowser(authorizeUrl);

            if (!browserOpened) {
                ConsoleFormatter.printWarning("Could not open browser automatically. Please open this URL manually:");
                System.out.println("\n  " + authorizeUrl + "\n");
            }

            // 5. Wait for callback
            ConsoleFormatter.printInfo("Waiting for authorization... (timeout: 5 minutes)");
            CallbackServer.CallbackData callbackData = callbackServer.waitForCallback(CALLBACK_TIMEOUT_SECONDS);

            // 6. Validate callback data
            validateCallbackData(callbackData, state);

            // 7. Exchange code for tokens
            ConsoleFormatter.printLoading("Exchanging authorization code for tokens...");
            Credentials credentials = exchangeCodeForTokens(
                    callbackData.code(),
                    callbackData.state(),
                    callbackData.codeVerifier()
            );

            // 8. Validate credentials
            validateCredentials(credentials);

            // 9. Save credentials
            TokenManager.saveCredentials(credentials);

            ConsoleFormatter.clearLine();
            ConsoleFormatter.printSuccess("Authentication successful!");

            return credentials;

        } catch (Exception e) {
            log.error("Login failed", e);
            ConsoleFormatter.clearLine();
            throw e;
        } finally {
            // Clean up callback server
            if (callbackServer != null) {
                try {
                    callbackServer.stop();
                } catch (Exception e) {
                    log.warn("Failed to stop callback server", e);
                }
            }
        }
    }

    /**
     * Get GitHub authorize URL from backend with retry logic
     */
    private static String getAuthorizeUrlWithRetry(String codeChallenge, String state) throws Exception {
        Exception lastException = null;

        for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
            try {
                return getAuthorizeUrl(codeChallenge, state);
            } catch (ConnectException e) {
                lastException = e;
                if (attempt < MAX_RETRIES) {
                    log.warn("Connection failed (attempt {}/{}), retrying in {}s...",
                            attempt, MAX_RETRIES, attempt);
                    Thread.sleep(1000 * attempt); // Exponential backoff
                }
            } catch (Exception e) {
                lastException = e;
                if (attempt < MAX_RETRIES) {
                    log.warn("Attempt {}/{} failed: {}, retrying...", attempt, MAX_RETRIES, e.getMessage());
                    Thread.sleep(1000);
                }
            }
        }

        throw new RuntimeException("Failed to get authorize URL after " + MAX_RETRIES + " attempts", lastException);
    }

    /**
     * Get GitHub authorize URL from backend
     */
    private static String getAuthorizeUrl(String codeChallenge, String state) throws Exception {
        String url = API_URL + "/auth/github?code_challenge=" + codeChallenge + "&state=" + state;
        log.debug("Requesting authorize URL from: {}", url);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .header("Accept", "application/json")
                .timeout(Duration.ofSeconds(TIMEOUT_SECONDS))
                .GET()
                .build();

        HttpResponse<String> response = HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString());

        log.debug("Response status: {}, body: {}", response.statusCode(), response.body());

        if (response.statusCode() != 200) {
            throw new RuntimeException("Failed to get authorize URL. Status: " + response.statusCode() +
                    ", Response: " + response.body());
        }

        Map<String, String> responseMap = OBJECT_MAPPER.readValue(response.body(),
                new TypeReference<Map<String, String>>() {});

        String authorizeUrl = responseMap.get("authorize_url");
        if (authorizeUrl == null || authorizeUrl.isBlank()) {
            throw new RuntimeException("No authorize_url in response: " + response.body());
        }

        return authorizeUrl;
    }

    /**
     * Validate callback data
     */
    private static void validateCallbackData(CallbackServer.CallbackData callbackData, String expectedState) {
        if (callbackData == null) {
            throw new RuntimeException("No callback data received. Please try again.");
        }

        if (callbackData.code() == null || callbackData.code().isBlank()) {
            throw new RuntimeException("Authorization code missing from callback.");
        }

        if (callbackData.state() == null || callbackData.state().isBlank()) {
            throw new RuntimeException("State parameter missing from callback.");
        }

        if (!callbackData.state().equals(expectedState)) {
            throw new RuntimeException("Security error: State mismatch - possible CSRF attack.");
        }

        if (callbackData.codeVerifier() == null || callbackData.codeVerifier().isBlank()) {
            throw new RuntimeException("Code verifier missing from callback.");
        }
    }

    /**
     * Validate credentials
     */
    private static void validateCredentials(Credentials credentials) {
        if (credentials == null) {
            throw new RuntimeException("No credentials received from server.");
        }

        if (credentials.getAccessToken() == null || credentials.getAccessToken().isBlank()) {
            throw new RuntimeException("Invalid credentials: Access token missing.");
        }

        if (credentials.getRefreshToken() == null || credentials.getRefreshToken().isBlank()) {
            log.warn("No refresh token received - token refresh may not work");
        }
    }

    /**
     * Exchange authorization code for access/refresh tokens
     */
    private static Credentials exchangeCodeForTokens(String code, String state, String codeVerifier) throws Exception {
        Map<String, String> requestBody = Map.of(
                "code", code,
                "state", state,
                "codeVerifier", codeVerifier
        );

        String jsonBody = OBJECT_MAPPER.writeValueAsString(requestBody);
        log.debug("Exchanging code for tokens at: {}/auth/github/callback", API_URL);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(API_URL + "/auth/github/callback"))
                .header("Content-Type", "application/json")
                .timeout(Duration.ofSeconds(TIMEOUT_SECONDS))
                .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                .build();

        HttpResponse<String> response = HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString());

        log.debug("Token exchange response status: {}, body: {}", response.statusCode(), response.body());

        if (response.statusCode() != 200) {
            String errorMessage = "Token exchange failed with status " + response.statusCode();
            try {
                Map<String, String> errorResponse = OBJECT_MAPPER.readValue(response.body(),
                        new TypeReference<Map<String, String>>() {});
                if (errorResponse.containsKey("message")) {
                    errorMessage = errorResponse.get("message");
                }
            } catch (Exception e) {
                log.debug("Could not parse error response", e);
            }
            throw new RuntimeException("Token exchange failed: " + errorMessage);
        }

        Credentials credentials = OBJECT_MAPPER.readValue(response.body(), Credentials.class);

        // Set default expiry if not provided by backend
        if (credentials.getExpiresAt() == 0) {
            long expiryTime = System.currentTimeMillis() + 180000; // 3 minutes
            credentials.setExpiresAt(expiryTime);
            log.debug("Set default expiry to: {}", expiryTime);
        }

        // Set default username if missing
        if (credentials.getUsername() == null || credentials.getUsername().isBlank()) {
            credentials.setUsername("user");
        }

        return credentials;
    }

    /**
     * Open browser with the given URL
     *
     * @param url URL to open
     * @return true if browser was opened successfully, false otherwise
     */
    private static boolean openBrowser(String url) {
        if (!Desktop.isDesktopSupported()) {
            log.warn("Desktop is not supported on this system");
            return false;
        }

        Desktop desktop = Desktop.getDesktop();
        if (!desktop.isSupported(Desktop.Action.BROWSE)) {
            log.warn("BROWSE action is not supported on this system");
            return false;
        }

        try {
            desktop.browse(new URI(url));
            return true;
        } catch (Exception e) {
            log.warn("Failed to open browser: {}", e.getMessage());
            return false;
        }
    }
}