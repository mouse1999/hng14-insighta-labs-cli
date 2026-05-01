package com.mouse.insighta.hng.cli.commands;

import com.mouse.insighta.hng.cli.model.Credentials;
import com.mouse.insighta.hng.cli.service.ApiClient;
import com.mouse.insighta.hng.cli.service.TokenManager;
import com.mouse.insighta.hng.cli.utils.ConsoleFormatter;
import picocli.CommandLine;

import java.util.concurrent.Callable;

@CommandLine.Command(name = "logout", description = "Clear stored credentials")
public class LogoutCommand implements Callable<Integer> {

    @Override
    public Integer call() throws Exception {
        Credentials credentials = TokenManager.loadCredentials();

        if (credentials == null) {
            ConsoleFormatter.printWarning("Not logged in.");
            return 0;
        }

        // Try to invalidate on backend
        try {
            ApiClient.logout(credentials.getRefreshToken());
            ConsoleFormatter.printInfo("Session invalidated on server");
        } catch (Exception e) {
            ConsoleFormatter.printWarning("Could not reach server, but local credentials will be cleared");
        }

        // Delete local credentials
        TokenManager.deleteCredentials();
        ConsoleFormatter.printSuccess("Successfully logged out");

        return 0;
    }
}
