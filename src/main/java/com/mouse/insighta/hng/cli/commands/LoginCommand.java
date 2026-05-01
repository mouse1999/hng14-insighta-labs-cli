package com.mouse.insighta.hng.cli.commands;

import com.mouse.insighta.hng.cli.exception.AuthenticationException;
import com.mouse.insighta.hng.cli.exception.NetworkException;
import com.mouse.insighta.hng.cli.exception.OAuthException;
import com.mouse.insighta.hng.cli.model.Credentials;
import com.mouse.insighta.hng.cli.service.ApiClient;
import com.mouse.insighta.hng.cli.service.AuthService;
import com.mouse.insighta.hng.cli.service.TokenManager;
import com.mouse.insighta.hng.cli.utils.ConsoleFormatter;
import lombok.extern.slf4j.Slf4j;
import picocli.CommandLine;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.Callable;

@Slf4j
@CommandLine.Command(name = "login", description = "Authenticate with GitHub OAuth")
public class LoginCommand implements Callable<Integer> {

    private static final boolean DEBUG = Boolean.parseBoolean(
            System.getenv().getOrDefault("INSIGHTA_DEBUG", "false")
    );

    @CommandLine.Option(names = {"--help"}, usageHelp = true, description = "Show this help message")
    private boolean help;

    @CommandLine.Option(names = {"--force"}, description = "Force login even if already authenticated")
    private boolean force;

    @Override
    public Integer call() throws Exception {
        try {
            // Check if already logged in
            if (!force && TokenManager.isLoggedIn()) {
                ConsoleFormatter.printWarning("Already logged in.");
                ConsoleFormatter.printInfo("Run 'insighta logout' first to switch accounts, or use '--force' to login again.");
                return 0;
            }

            if (force && TokenManager.isLoggedIn()) {
                ConsoleFormatter.printInfo("Force login mode: Logging out current session...");
                logoutCurrentSession();
            }

            ConsoleFormatter.printInfo("Starting GitHub authentication...");

            Credentials credentials = AuthService.login();

            if (credentials == null) {
                ConsoleFormatter.printError("Login failed: No credentials received");
                return 1;
            }

            displayLoginSuccess(credentials);
            displayTokenExpiry(credentials);
            displayRoleInfo(credentials);

            return 0;

        } catch (ConnectException e) {
            handleConnectionError(e);
            return 1;

        } catch (SocketTimeoutException e) {
            handleTimeoutError(e);
            return 1;

        } catch (OAuthException e) {
            handleOAuthError(e);
            return 1;

        } catch (AuthenticationException e) {
            handleAuthenticationError(e);
            return 1;

        } catch (NetworkException e) {
            handleNetworkError(e);
            return 1;

        } catch (Exception e) {
            handleGenericError(e);
            return 1;
        }
    }

    /**
     * Logout current session
     */
    private void logoutCurrentSession() {
        try {
            Credentials oldCreds = TokenManager.loadCredentials();
            if (oldCreds != null && oldCreds.getRefreshToken() != null) {
                try {
                    ApiClient.logout(oldCreds.getRefreshToken());
                    log.debug("Successfully logged out from server");
                } catch (Exception e) {
                    log.debug("Server logout failed (may already be expired): {}", e.getMessage());
                }
            }
            TokenManager.deleteCredentials();
            ConsoleFormatter.printInfo("Previous session cleared.");
        } catch (Exception e) {
            ConsoleFormatter.printWarning("Could not clear previous session: " + e.getMessage());
            log.warn("Logout cleanup failed", e);
        }
    }

    /**
     * Display login success message
     */
    private void displayLoginSuccess(Credentials credentials) {
        ConsoleFormatter.printSuccess("Logged in as @" + credentials.getUsername());
    }

    /**
     * Display token expiry information
     */
    private void displayTokenExpiry(Credentials credentials) {
        if (credentials.getExpiresAt() > 0) {
            LocalDateTime expiry = LocalDateTime.ofInstant(
                    Instant.ofEpochMilli(credentials.getExpiresAt()),
                    ZoneId.systemDefault()
            );

            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
            String expiryFormatted = expiry.format(formatter);

            // Calculate time remaining
            long minutesRemaining = java.time.Duration.between(LocalDateTime.now(), expiry).toMinutes();
            long secondsRemaining = java.time.Duration.between(LocalDateTime.now(), expiry).toSeconds() % 60;

            if (minutesRemaining > 5) {
                ConsoleFormatter.printInfo(String.format("Token expires at: %s (%d minutes remaining)",
                        expiryFormatted, minutesRemaining));
            } else if (minutesRemaining > 0) {
                ConsoleFormatter.printWarning(String.format("Token expires at: %s (%d minutes, %d seconds remaining)",
                        expiryFormatted, minutesRemaining, secondsRemaining));
            } else {
                ConsoleFormatter.printError(String.format("Token expires at: %s (EXPIRED - please login again)",
                        expiryFormatted));
            }
        } else {
            log.debug("No expiry information available from server");
        }
    }

    /**
     * Display role information
     */
    private void displayRoleInfo(Credentials credentials) {
        if (credentials.getRole() != null && !credentials.getRole().isEmpty()) {
            ConsoleFormatter.printInfo("Role: " + credentials.getRole());
            if ("analyst".equalsIgnoreCase(credentials.getRole())) {
                ConsoleFormatter.printInfo("📖 You have read-only access. Admin privileges required for write operations.");
            } else if ("admin".equalsIgnoreCase(credentials.getRole())) {
                ConsoleFormatter.printInfo("🔧 You have full administrative access.");
            }
        }
    }

    /**
     * Handle connection errors
     */
    private void handleConnectionError(ConnectException e) {
        String apiUrl = System.getenv().getOrDefault("INSIGHTA_API_URL", "http://localhost:8080");
        ConsoleFormatter.printError("Cannot connect to Insighta API server at " + apiUrl);
        ConsoleFormatter.printInfo("Please ensure:");
        ConsoleFormatter.printInfo("  1. The backend server is running");
        ConsoleFormatter.printInfo("  2. The API URL is correct (set INSIGHTA_API_URL if different)");
        ConsoleFormatter.printInfo("  3. No firewall is blocking the connection");
        if (DEBUG) {
            ConsoleFormatter.printDebug(e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * Handle timeout errors
     */
    private void handleTimeoutError(SocketTimeoutException e) {
        ConsoleFormatter.printError("Connection timeout. Please check your network and try again.");
        if (DEBUG) {
            ConsoleFormatter.printDebug(e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * Handle OAuth errors
     */
    private void handleOAuthError(OAuthException e) {
        ConsoleFormatter.printError("GitHub authentication failed: " + e.getMessage());
        ConsoleFormatter.printInfo("Please ensure you have granted access to the application.");
        if (DEBUG) {
            ConsoleFormatter.printDebug(e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * Handle authentication errors
     */
    private void handleAuthenticationError(AuthenticationException e) {
        ConsoleFormatter.printError("Authentication failed: " + e.getMessage());
        if (DEBUG) {
            ConsoleFormatter.printDebug(e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * Handle network errors
     */
    private void handleNetworkError(NetworkException e) {
        ConsoleFormatter.printError("Network error: " + e.getMessage());
        ConsoleFormatter.printInfo("Please check your internet connection.");
        if (DEBUG) {
            ConsoleFormatter.printDebug(e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * Handle generic/unknown errors
     */
    private void handleGenericError(Exception e) {
        ConsoleFormatter.printError("Login failed: " + e.getMessage());
        if (DEBUG) {
            ConsoleFormatter.printHeader("Debug Information:");
            ConsoleFormatter.printInfo("Exception Type: " + e.getClass().getName());
            ConsoleFormatter.printInfo("Message: " + e.getMessage());
            e.printStackTrace();
        } else {
            ConsoleFormatter.printInfo("Run with INSIGHTA_DEBUG=true for more details.");
        }
        log.error("Login failed", e);
    }
}