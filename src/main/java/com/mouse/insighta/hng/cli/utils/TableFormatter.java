package com.mouse.insighta.hng.cli.utils;

import com.mouse.insighta.hng.cli.model.Profile;
import org.fusesource.jansi.Ansi;
import org.fusesource.jansi.AnsiConsole;

import java.util.List;

import static org.fusesource.jansi.Ansi.ansi;

/**
 * Utility class for formatting and displaying profile data in tables.
 * Creates ASCII art tables with proper alignment and truncation.
 */
public class TableFormatter {

    private static final int MAX_ID_WIDTH = 12;
    private static final int MAX_NAME_WIDTH = 30;
    private static final int DEFAULT_DATE_WIDTH = 20;

    /**
     * Print a list of profiles as a formatted table
     *
     * @param profiles List of profiles to display
     */
    public static void printProfiles(List<Profile> profiles) {
        if (profiles == null || profiles.isEmpty()) {
            ConsoleFormatter.printWarning("No profiles found");
            return;
        }

        // Calculate column widths
        int idWidth = calculateIdWidth(profiles);
        int nameWidth = calculateNameWidth(profiles);
        int genderWidth = calculateGenderWidth(profiles);
        int ageWidth = 5; // Fixed width for age
        int countryWidth = calculateCountryWidth(profiles);
        int dateWidth = DEFAULT_DATE_WIDTH;

        // Build table borders
        String topBorder = buildTopBorder(idWidth, nameWidth, genderWidth, ageWidth, countryWidth, dateWidth);
        String separator = buildSeparator(idWidth, nameWidth, genderWidth, ageWidth, countryWidth, dateWidth);
        String bottomBorder = buildBottomBorder(idWidth, nameWidth, genderWidth, ageWidth, countryWidth, dateWidth);
        String format = buildFormatString(idWidth, nameWidth, genderWidth, ageWidth, countryWidth, dateWidth);

        // Print table header
        System.out.print(topBorder);
        System.out.printf(format, "ID", "Name", "Gender", "Age", "Country", "Created At");
        System.out.print(separator);

        // Print each profile row
        for (Profile profile : profiles) {
            String idShort = truncateId(profile.getId().toString());
            String createdAt = formatCreatedAt(profile.getCreatedAt());

            System.out.printf(format,
                    idShort,
                    truncate(profile.getName(), nameWidth),
                    profile.getGender() != null ? profile.getGender() : "N/A",
                    profile.getAge() != null ? profile.getAge() : "N/A",
                    truncate(profile.getCountryName() != null ? profile.getCountryName() : "N/A", countryWidth),
                    createdAt
            );
        }

        // Print table footer
        System.out.print(bottomBorder);
    }

    /**
     * Print a single profile with detailed formatting
     *
     * @param profile Profile to display
     */
    public static void printSingleProfile(Profile profile) {
        if (profile == null) {
            ConsoleFormatter.printError("No profile data available");
            return;
        }

        ConsoleFormatter.printHeader("Profile Details:");
        System.out.println(ansi().fg(Ansi.Color.CYAN).a("┌─────────────────────────────────────────────────────────────┐").reset());

        // ID
        System.out.printf(String.valueOf(Ansi.ansi().fg(Ansi.Color.WHITE).a("│ %-15s").reset()), "ID:");
        System.out.printf(String.valueOf(Ansi.ansi().fg(Ansi.Color.YELLOW).a(" %-45s").reset()), profile.getId());
        System.out.println(ansi().fg(Ansi.Color.CYAN).a("│").reset());

        // Name
        System.out.printf(String.valueOf(Ansi.ansi().fg(Ansi.Color.WHITE).a("│ %-15s").reset()), "Name:");
        System.out.printf(String.valueOf(Ansi.ansi().fg(Ansi.Color.YELLOW).a(" %-45s").reset()), profile.getName());
        System.out.println(ansi().fg(Ansi.Color.CYAN).a("│").reset());

        // Gender with probability
        System.out.printf(String.valueOf(Ansi.ansi().fg(Ansi.Color.WHITE).a("│ %-15s").reset()), "Gender:");
        String genderInfo = profile.getGender() != null ? profile.getGender() : "N/A";
        if (profile.getGenderProbability() != null) {
            genderInfo += String.format(" (%.2f%%)", profile.getGenderProbability() * 100);
        }
        System.out.printf(String.valueOf(Ansi.ansi().fg(Ansi.Color.YELLOW).a(" %-45s").reset()), genderInfo);
        System.out.println(ansi().fg(Ansi.Color.CYAN).a("│").reset());

        // Age with group
        System.out.printf(String.valueOf(Ansi.ansi().fg(Ansi.Color.WHITE).a("│ %-15s").reset()), "Age:");
        String ageInfo = profile.getAge() != null ? String.valueOf(profile.getAge()) : "N/A";
        if (profile.getAgeGroup() != null) {
            ageInfo += String.format(" (%s)", profile.getAgeGroup());
        }
        System.out.printf(String.valueOf(Ansi.ansi().fg(Ansi.Color.YELLOW).a(" %-45s").reset()), ageInfo);
        System.out.println(ansi().fg(Ansi.Color.CYAN).a("│").reset());

        // Country with probability
        System.out.printf(String.valueOf(Ansi.ansi().fg(Ansi.Color.WHITE).a("│ %-15s").reset()), "Country:");
        String countryInfo = profile.getCountryName() != null ? profile.getCountryName() : "N/A";
        if (profile.getCountryId() != null && profile.getCountryProbability() != null) {
            countryInfo += String.format(" (%s, %.2f%%)", profile.getCountryId(), profile.getCountryProbability() * 100);
        }
        System.out.printf(String.valueOf(Ansi.ansi().fg(Ansi.Color.YELLOW).a(" %-45s").reset()), countryInfo);
        System.out.println(ansi().fg(Ansi.Color.CYAN).a("│").reset());

        // Created At
        System.out.printf(String.valueOf(Ansi.ansi().fg(Ansi.Color.WHITE).a("│ %-15s").reset()), "Created:");
        String createdInfo = profile.getCreatedAt() != null ? profile.getCreatedAt().toString() : "N/A";
        System.out.printf(String.valueOf(Ansi.ansi().fg(Ansi.Color.YELLOW).a(" %-45s").reset()), createdInfo);
        System.out.println(ansi().fg(Ansi.Color.CYAN).a("│").reset());

        System.out.println(ansi().fg(Ansi.Color.CYAN).a("└─────────────────────────────────────────────────────────────┘").reset());
    }

    // ==================== PRIVATE HELPER METHODS ====================

    /**
     * Calculate optimal ID column width based on profile data
     */
    private static int calculateIdWidth(List<Profile> profiles) {
        int width = 10;
        for (Profile p : profiles) {
            String id = p.getId().toString();
            int idLength = Math.min(8, id.length());
            width = Math.max(width, idLength + 3); // +3 for "..."
        }
        return Math.min(width, MAX_ID_WIDTH);
    }

    /**
     * Calculate optimal Name column width based on profile data
     */
    private static int calculateNameWidth(List<Profile> profiles) {
        int width = 25;
        for (Profile p : profiles) {
            if (p.getName() != null) {
                width = Math.max(width, p.getName().length());
            }
        }
        return Math.min(width, MAX_NAME_WIDTH);
    }

    /**
     * Calculate optimal Gender column width based on profile data
     */
    private static int calculateGenderWidth(List<Profile> profiles) {
        int width = 8;
        for (Profile p : profiles) {
            if (p.getGender() != null) {
                width = Math.max(width, p.getGender().length());
            }
        }
        return width;
    }

    /**
     * Calculate optimal Country column width based on profile data
     */
    private static int calculateCountryWidth(List<Profile> profiles) {
        int width = 20;
        for (Profile p : profiles) {
            if (p.getCountryName() != null) {
                width = Math.max(width, p.getCountryName().length());
            }
        }
        return Math.min(width, 25);
    }

    /**
     * Truncate ID to first 8 characters plus ellipsis
     */
    private static String truncateId(String id) {
        if (id == null) return "N/A";
        if (id.length() <= 8) return id;
        return id.substring(0, 8) + "...";
    }

    /**
     * Format created at timestamp for display
     */
    private static String formatCreatedAt(Object createdAt) {
        if (createdAt == null) return "N/A";
        String dateStr = createdAt.toString();
        if (dateStr.length() > 16) {
            return dateStr.substring(0, 16);
        }
        return dateStr;
    }

    /**
     * Truncate string to maximum length with ellipsis
     */
    private static String truncate(String s, int maxLength) {
        if (s == null) return "N/A";
        if (s.length() <= maxLength) return s;
        return s.substring(0, maxLength - 3) + "...";
    }

    /**
     * Build the top border of the table
     */
    private static String buildTopBorder(int idW, int nameW, int genderW, int ageW, int countryW, int dateW) {
        return "┌─" + "─".repeat(idW) + "─┬─" + "─".repeat(nameW) + "─┬─" + "─".repeat(genderW) +
                "─┬─" + "─".repeat(ageW) + "─┬─" + "─".repeat(countryW) + "─┬─" + "─".repeat(dateW) + "─┐\n";
    }

    /**
     * Build the separator between header and data rows
     */
    private static String buildSeparator(int idW, int nameW, int genderW, int ageW, int countryW, int dateW) {
        return "├─" + "─".repeat(idW) + "─┼─" + "─".repeat(nameW) + "─┼─" + "─".repeat(genderW) +
                "─┼─" + "─".repeat(ageW) + "─┼─" + "─".repeat(countryW) + "─┼─" + "─".repeat(dateW) + "─┤\n";
    }

    /**
     * Build the bottom border of the table
     */
    private static String buildBottomBorder(int idW, int nameW, int genderW, int ageW, int countryW, int dateW) {
        return "└─" + "─".repeat(idW) + "─┴─" + "─".repeat(nameW) + "─┴─" + "─".repeat(genderW) +
                "─┴─" + "─".repeat(ageW) + "─┴─" + "─".repeat(countryW) + "─┴─" + "─".repeat(dateW) + "─┘\n";
    }

    /**
     * Build the format string for table rows
     */
    private static String buildFormatString(int idW, int nameW, int genderW, int ageW, int countryW, int dateW) {
        return "│ %-" + idW + "s │ %-" + nameW + "s │ %-" + genderW + "s │ %" + ageW +
                "s │ %-" + countryW + "s │ %-" + dateW + "s │\n";
    }
}