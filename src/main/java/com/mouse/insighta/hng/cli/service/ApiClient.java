package com.mouse.insighta.hng.cli.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mouse.insighta.hng.cli.exception.ApiException;
import com.mouse.insighta.hng.cli.model.Credentials;
import com.mouse.insighta.hng.cli.model.ErrorResponse;
import com.mouse.insighta.hng.cli.utils.ConsoleFormatter;
import lombok.extern.slf4j.Slf4j;

import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

@Slf4j
public class ApiClient {

    private static final String DEFAULT_API_URL = "https://tri-service-profiler-production.up.railway.app";
    private static final String API_URL = System.getenv().getOrDefault("INSIGHTA_API_URL", DEFAULT_API_URL);
    private static final int TIMEOUT_SECONDS = Integer.parseInt(System.getenv().getOrDefault("INSIGHTA_TIMEOUT", "30"));
    private static final int MAX_RETRIES = 3;

    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(TIMEOUT_SECONDS))
            .build();

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    /**
     * Make authenticated GET request
     */
    public static <T> T getAuthenticated(String path, Class<T> responseType) throws Exception {
        return makeAuthenticatedRequest("GET", path, null, responseType, 0);
    }

    /**
     * Make authenticated GET request with TypeReference (for generic types)
     */
    public static <T> T getAuthenticated(String path, TypeReference<T> typeReference) throws Exception {
        String responseBody = makeRawAuthenticatedRequest("GET", path, null, 0);
        return OBJECT_MAPPER.readValue(responseBody, typeReference);
    }

    /**
     * Make authenticated POST request
     */
    public static <T> T postAuthenticated(String path, Object body, Class<T> responseType) throws Exception {
        return makeAuthenticatedRequest("POST", path, body, responseType, 0);
    }

    /**
     * Make authenticated DELETE request
     */
    public static <T> T deleteAuthenticated(String path, Class<T> responseType) throws Exception {
        return makeAuthenticatedRequest("DELETE", path, null, responseType, 0);
    }

    /**
     * Core authenticated request method with retry support
     */
    private static <T> T makeAuthenticatedRequest(String method, String path, Object body,
                                                  Class<T> responseType, int retryCount) throws Exception {
        try {
            String responseBody = makeRawAuthenticatedRequest(method, path, body, retryCount);

            if (responseType == String.class) {
                return (T) responseBody;
            }

            return OBJECT_MAPPER.readValue(responseBody, responseType);

        } catch (ApiException e) {
            if (e.getStatusCode() == 401 && retryCount < MAX_RETRIES) {
                log.debug("Retrying request after token refresh (attempt {})", retryCount + 1);
                return makeAuthenticatedRequest(method, path, body, responseType, retryCount + 1);
            }
            throw e;
        }
    }

    /**
     * Make raw authenticated request and return response body as string
     */
    private static String makeRawAuthenticatedRequest(String method, String path, Object body, int retryCount) throws Exception {
        Credentials credentials = TokenManager.loadCredentials();

        if (credentials == null) {
            throw new ApiException(401, "Not logged in. Run 'insighta login' first.");
        }

        // Check if token needs refresh (only on first attempt, not on retries)
        if (retryCount == 0 && credentials.needsRefresh()) {
            ConsoleFormatter.printInfo("Token expiring soon, refreshing...");
            credentials = refreshToken(credentials.getRefreshToken());
            if (credentials != null) {
                TokenManager.saveCredentials(credentials);
            } else {
                throw new ApiException(401, "Failed to refresh token. Please login again.");
            }
        }

        // Build request
        HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
                .uri(URI.create(API_URL + path))
                .header("Authorization", "Bearer " + credentials.getAccessToken())
                .header("X-API-Version", "1")
                .header("Accept", "application/json")
                .timeout(Duration.ofSeconds(TIMEOUT_SECONDS));

        if (body != null) {
            String jsonBody = OBJECT_MAPPER.writeValueAsString(body);
            requestBuilder.header("Content-Type", "application/json")
                    .method(method, HttpRequest.BodyPublishers.ofString(jsonBody));
        } else if ("POST".equals(method)) {
            requestBuilder.POST(HttpRequest.BodyPublishers.noBody());
        } else {
            requestBuilder.method(method, HttpRequest.BodyPublishers.noBody());
        }

        HttpResponse<String> response;
        try {
            response = HTTP_CLIENT.send(requestBuilder.build(), HttpResponse.BodyHandlers.ofString());
        } catch (ConnectException e) {
            throw new ApiException(503, "Cannot connect to Insighta API server at " + API_URL);
        } catch (java.net.SocketTimeoutException e) {
            throw new ApiException(504, "Connection timeout. Please try again.");
        } catch (Exception e) {
            throw new ApiException(500, "Network error: " + e.getMessage());
        }

        // Handle 401 - token expired (only retry once)
        if (response.statusCode() == 401 && retryCount == 0) {
            ConsoleFormatter.printWarning("Token expired, refreshing...");
            credentials = refreshToken(credentials.getRefreshToken());
            if (credentials != null) {
                TokenManager.saveCredentials(credentials);
                return makeRawAuthenticatedRequest(method, path, body, retryCount + 1);
            } else {
                throw new ApiException(401, "Token expired. Please login again: insighta login");
            }
        }

        // Handle error responses
        if (response.statusCode() >= 400) {
            try {
                ErrorResponse error = OBJECT_MAPPER.readValue(response.body(), ErrorResponse.class);
                throw new ApiException(response.statusCode(), error.getMessage());
            } catch (ApiException e) {
                throw e;
            } catch (Exception e) {
                throw new ApiException(response.statusCode(),
                        String.format("Request failed (HTTP %d): %s", response.statusCode(), response.body()));
            }
        }

        return response.body();
    }

    /**
     * Refresh access token using refresh token
     */
    private static Credentials refreshToken(String refreshToken) throws Exception {
        if (refreshToken == null || refreshToken.isBlank()) {
            log.warn("No refresh token available");
            return null;
        }

        Map<String, String> request = Map.of("refresh_token", refreshToken);
        String requestBody = OBJECT_MAPPER.writeValueAsString(request);

        HttpRequest httpRequest = HttpRequest.newBuilder()
                .uri(URI.create(API_URL + "/auth/refresh"))
                .header("Content-Type", "application/json")
                .timeout(Duration.ofSeconds(TIMEOUT_SECONDS))
                .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                .build();

        try {
            HttpResponse<String> response = HTTP_CLIENT.send(httpRequest, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() == 200) {
                Credentials newCredentials = OBJECT_MAPPER.readValue(response.body(), Credentials.class);

                // Validate new credentials
                if (newCredentials.getAccessToken() == null || newCredentials.getAccessToken().isBlank()) {
                    log.error("Refresh token response missing access token");
                    return null;
                }

                log.debug("Token refreshed successfully");
                return newCredentials;
            } else if (response.statusCode() == 401) {
                log.warn("Refresh token expired or invalid");
                return null;
            } else {
                log.warn("Refresh token failed with status: {}", response.statusCode());
                return null;
            }
        } catch (Exception e) {
            log.error("Refresh token request failed: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Call logout endpoint
     */
    public static void logout(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            log.debug("No refresh token provided for logout");
            return;
        }

        try {
            Map<String, String> request = Map.of("refresh_token", refreshToken);
            String requestBody = OBJECT_MAPPER.writeValueAsString(request);

            HttpRequest httpRequest = HttpRequest.newBuilder()
                    .uri(URI.create(API_URL + "/auth/logout"))
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofSeconds(TIMEOUT_SECONDS))
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                    .build();

            HttpResponse<String> response = HTTP_CLIENT.send(httpRequest, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() == 200) {
                log.debug("Logout successful on server");
            } else {
                log.warn("Logout returned status: {}", response.statusCode());
            }
        } catch (Exception e) {
            log.warn("Logout API call failed: {}", e.getMessage());
        }
    }

}