package com.mouse.insighta.hng.cli.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mouse.insighta.hng.cli.model.Credentials;

import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermission;
import java.util.HashSet;
import java.util.Set;

@Slf4j
public class TokenManager {

    private static final String CONFIG_DIR = System.getProperty("user.home") + "/.insighta";
    private static final String CREDENTIALS_FILE = CONFIG_DIR + "/credentials.json";
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    /**
     * Save credentials to file system with secure permissions
     */
    public static void saveCredentials(Credentials credentials) throws IOException {
        Files.createDirectories(Paths.get(CONFIG_DIR));

        String json = OBJECT_MAPPER.writerWithDefaultPrettyPrinter()
                .writeValueAsString(credentials);

        Path credPath = Paths.get(CREDENTIALS_FILE);
        Files.write(credPath, json.getBytes());

        // Set file permissions to 600 (owner read/write only)
        if (!System.getProperty("os.name").toLowerCase().contains("windows")) {
            Set<PosixFilePermission> perms = new HashSet<>();
            perms.add(PosixFilePermission.OWNER_READ);
            perms.add(PosixFilePermission.OWNER_WRITE);
            Files.setPosixFilePermissions(credPath, perms);
        }

        log.debug("Credentials saved to {}", CREDENTIALS_FILE);
    }

    /**
     * Load credentials from file system
     */
    public static Credentials loadCredentials() throws IOException {
        Path credPath = Paths.get(CREDENTIALS_FILE);

        if (!Files.exists(credPath)) {
            return null;
        }

        String json = Files.readString(credPath);
        return OBJECT_MAPPER.readValue(json, Credentials.class);
    }

    /**
     * Delete credentials file (logout)
     */
    public static void deleteCredentials() throws IOException {
        Path credPath = Paths.get(CREDENTIALS_FILE);
        if (Files.exists(credPath)) {
            Files.delete(credPath);
            log.info("Credentials deleted");
        }
    }

    /**
     * Check if user is logged in
     */
    public static boolean isLoggedIn() {
        try {
            return loadCredentials() != null;
        } catch (IOException e) {
            return false;
        }
    }
}
