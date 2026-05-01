package com.mouse.insighta.hng.cli.commands;

import com.mouse.insighta.hng.cli.model.Credentials;
import com.mouse.insighta.hng.cli.service.TokenManager;
import com.mouse.insighta.hng.cli.utils.ConsoleFormatter;
import picocli.CommandLine;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.Callable;

@CommandLine.Command(name = "whoami", description = "Display current authenticated user")
public class WhoamiCommand implements Callable<Integer> {

    @Override
    public Integer call() throws Exception {
        Credentials credentials = TokenManager.loadCredentials();

        if (credentials == null) {
            ConsoleFormatter.printError("Not logged in. Run 'insighta login' first.");
            return 1;
        }

        ConsoleFormatter.printHeader("User Information:");
        System.out.printf("  Username:     @%s%n", credentials.getUsername());
        System.out.printf("  Role:         %s%n", credentials.getRole() != null ? credentials.getRole() : "analyst");
        System.out.printf("  Avatar URL:   %s%n", credentials.getAvatarUrl());

        // Token expiry
        LocalDateTime expiry = LocalDateTime.ofInstant(
                Instant.ofEpochMilli(credentials.getExpiresAt()),
                ZoneId.systemDefault()
        );

        long minutesRemaining = ChronoUnit.MINUTES.between(LocalDateTime.now(), expiry);
        String expiryStatus = minutesRemaining > 0
                ? String.format("%d minutes remaining", minutesRemaining)
                : "EXPIRED";

        System.out.printf("  Token Expiry: %s (%s)%n",
                expiry.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")),
                expiryStatus);

        return 0;
    }
}
