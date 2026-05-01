package com.mouse.insighta.hng.cli.commands;

import com.fasterxml.jackson.core.type.TypeReference;
import com.mouse.insighta.hng.cli.exception.ApiException;
import com.mouse.insighta.hng.cli.model.PaginatedResponse;
import com.mouse.insighta.hng.cli.model.Profile;
import com.mouse.insighta.hng.cli.service.ApiClient;
import com.mouse.insighta.hng.cli.utils.ConsoleFormatter;
import com.mouse.insighta.hng.cli.utils.TableFormatter;
import picocli.CommandLine;

import java.io.FileWriter;
import java.io.PrintWriter;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Callable;

@CommandLine.Command(name = "profiles", description = "Manage profiles",
        subcommands = {
                ProfilesCommand.ListCommand.class,
                ProfilesCommand.GetCommand.class,
                ProfilesCommand.SearchCommand.class,
                ProfilesCommand.CreateCommand.class,
                ProfilesCommand.ExportCommand.class,
                CommandLine.HelpCommand.class
        })
public class ProfilesCommand implements Callable<Integer> {

    @Override
    public Integer call() {
        System.out.println("Run 'insighta profiles --help' for available commands");
        return 0;
    }

    @CommandLine.Command(name = "list", description = "List profiles with filters")
    public static class ListCommand implements Callable<Integer> {

        @CommandLine.Option(names = "--gender", description = "Filter by gender (male/female)")
        private String gender;

        @CommandLine.Option(names = "--country", description = "Filter by country code")
        private String country;

        @CommandLine.Option(names = "--age-group", description = "Filter by age group")
        private String ageGroup;

        @CommandLine.Option(names = "--min-age", description = "Minimum age")
        private Integer minAge;

        @CommandLine.Option(names = "--max-age", description = "Maximum age")
        private Integer maxAge;

        @CommandLine.Option(names = "--sort-by", description = "Sort by field (age, created_at, name)")
        private String sortBy = "createdAt";

        @CommandLine.Option(names = "--order", description = "Sort order (asc/desc)")
        private String order = "desc";

        @CommandLine.Option(names = "--page", description = "Page number")
        private int page = 1;

        @CommandLine.Option(names = "--limit", description = "Items per page (max 50)")
        private int limit = 10;

        @Override
        public Integer call() throws Exception {
            try {
                ConsoleFormatter.printLoading("Fetching profiles...");

                // Build query parameters
                Map<String, Object> params = new HashMap<>();
                if (gender != null && !gender.isBlank()) params.put("gender", gender);
                if (country != null && !country.isBlank()) params.put("country_id", country);
                if (ageGroup != null && !ageGroup.isBlank()) params.put("age_group", ageGroup);
                if (minAge != null) params.put("min_age", minAge);
                if (maxAge != null) params.put("max_age", maxAge);
                params.put("sort_by", sortBy);
                params.put("order", order);
                params.put("page", page);
                params.put("limit", Math.min(limit, 50));

                // Build query string
                StringBuilder queryString = new StringBuilder("/api/profiles?");
                params.forEach((k, v) -> queryString.append(k).append("=").append(v).append("&"));
                String path = queryString.toString().replaceAll("&$", "");

                // Use TypeReference for generic response
                PaginatedResponse<Profile> response = ApiClient.getAuthenticated(path,
                        new TypeReference<PaginatedResponse<Profile>>() {});

                ConsoleFormatter.clearLine();
                ConsoleFormatter.printSuccess("Found " + response.getTotal() + " profiles\n");

                if (response.getData() != null && !response.getData().isEmpty()) {
                    TableFormatter.printProfiles(response.getData());

                    System.out.printf("\n📄 Page %d of %d (Total: %d profiles)\n",
                            response.getPage(), response.getTotalPages(), response.getTotal());

                    if (response.getPage() < response.getTotalPages()) {
                        ConsoleFormatter.printInfo("Next page: insighta profiles list --page " + (response.getPage() + 1));
                    }
                } else {
                    ConsoleFormatter.printWarning("No profiles found");
                }

                return 0;

            } catch (ApiException e) {
                ConsoleFormatter.clearLine();
                if (e.getStatusCode() == 401) {
                    ConsoleFormatter.printError("Session expired. Please run 'insighta login' again.");
                } else if (e.getStatusCode() == 403) {
                    ConsoleFormatter.printError("Access denied. Insufficient permissions.");
                } else if (e.getStatusCode() == 429) {
                    ConsoleFormatter.printError("Rate limit exceeded. Please wait before trying again.");
                } else {
                    ConsoleFormatter.printError("Failed to fetch profiles: " + e.getMessage());
                }
                return 1;
            } catch (Exception e) {
                ConsoleFormatter.clearLine();
                ConsoleFormatter.printError("Unexpected error: " + e.getMessage());
                e.printStackTrace();
                return 1;
            }
        }
    }

    @CommandLine.Command(name = "get", description = "Get profile by ID")
    public static class GetCommand implements Callable<Integer> {

        @CommandLine.Parameters(index = "0", description = "Profile UUID")
        private String id;

        @Override
        public Integer call() throws Exception {
            try {
                // Validate UUID format
                if (!id.matches("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")) {
                    ConsoleFormatter.printError("Invalid UUID format. Please provide a valid profile ID.");
                    return 1;
                }

                ConsoleFormatter.printLoading("Fetching profile...");

                Profile profile = ApiClient.getAuthenticated("/api/profiles/" + id, Profile.class);

                ConsoleFormatter.clearLine();
                TableFormatter.printSingleProfile(profile);

                return 0;

            } catch (ApiException e) {
                ConsoleFormatter.clearLine();
                if (e.getStatusCode() == 404) {
                    ConsoleFormatter.printError("Profile not found with ID: " + id);
                } else if (e.getStatusCode() == 401) {
                    ConsoleFormatter.printError("Session expired. Please run 'insighta login' again.");
                } else {
                    ConsoleFormatter.printError("Failed to fetch profile: " + e.getMessage());
                }
                return 1;
            }
        }
    }

    @CommandLine.Command(name = "search", description = "Natural language search")
    public static class SearchCommand implements Callable<Integer> {

        @CommandLine.Parameters(index = "0", description = "Search query")
        private String query;

        @CommandLine.Option(names = "--page", description = "Page number")
        private int page = 1;

        @CommandLine.Option(names = "--limit", description = "Items per page")
        private int limit = 10;

        @Override
        public Integer call() throws Exception {
            try {
                if (query == null || query.trim().isEmpty()) {
                    ConsoleFormatter.printError("Search query cannot be empty");
                    return 1;
                }

                if (query.length() > 100) {
                    ConsoleFormatter.printError("Query too long (max 100 characters)");
                    return 1;
                }

                ConsoleFormatter.printLoading("Searching for \"" + query + "\"...");

                String path = String.format("/api/profiles/search?q=%s&page=%d&limit=%d",
                        java.net.URLEncoder.encode(query, "UTF-8"), page, Math.min(limit, 50));

                PaginatedResponse<Profile> response = ApiClient.getAuthenticated(path,
                        new TypeReference<PaginatedResponse<Profile>>() {});

                ConsoleFormatter.clearLine();
                ConsoleFormatter.printSuccess("Found " + response.getTotal() + " profiles\n");

                if (response.getData() != null && !response.getData().isEmpty()) {
                    TableFormatter.printProfiles(response.getData());
                    System.out.printf("\n📄 Page %d of %d (Total: %d profiles)\n",
                            response.getPage(), response.getTotalPages(), response.getTotal());
                } else {
                    ConsoleFormatter.printWarning("No profiles match your search");
                }

                return 0;

            } catch (ApiException e) {
                ConsoleFormatter.clearLine();
                if (e.getStatusCode() == 400) {
                    ConsoleFormatter.printError("Invalid search query. Please try a different search.");
                } else {
                    ConsoleFormatter.printError("Search failed: " + e.getMessage());
                }
                return 1;
            }
        }
    }

    @CommandLine.Command(name = "create", description = "Create a new profile (Admin only)")
    public static class CreateCommand implements Callable<Integer> {

        @CommandLine.Option(names = "--name", required = true, description = "Profile name")
        private String name;

        @Override
        public Integer call() throws Exception {
            try {
                // Validate name
                if (name == null || name.isBlank()) {
                    ConsoleFormatter.printError("Name cannot be empty");
                    return 1;
                }

                if (!name.matches("^[a-zA-Z]+$")) {
                    ConsoleFormatter.printError("Name must contain only letters (A-Z, a-z)");
                    return 1;
                }

                if (name.length() > 100) {
                    ConsoleFormatter.printError("Name too long (max 100 characters)");
                    return 1;
                }

                ConsoleFormatter.printLoading("Creating profile \"" + name + "\"...");

                Map<String, String> request = Map.of("name", name);

                Profile profile = ApiClient.postAuthenticated("/api/profiles", request, Profile.class);

                ConsoleFormatter.clearLine();
                ConsoleFormatter.printSuccess("Profile created successfully!\n");
                TableFormatter.printSingleProfile(profile);

                return 0;

            } catch (ApiException e) {
                ConsoleFormatter.clearLine();
                if (e.getStatusCode() == 403) {
                    ConsoleFormatter.printError("Access denied: Admin role required to create profiles");
                    ConsoleFormatter.printInfo("Please contact an administrator to request access.");
                } else if (e.getStatusCode() == 400) {
                    ConsoleFormatter.printError("Invalid profile data: " + e.getMessage());
                } else if (e.getStatusCode() == 409) {
                    ConsoleFormatter.printError("Profile already exists with this name");
                } else {
                    ConsoleFormatter.printError("Failed to create profile: " + e.getMessage());
                }
                return 1;
            }
        }
    }

    @CommandLine.Command(name = "export", description = "Export profiles to CSV")
    public static class ExportCommand implements Callable<Integer> {

        @CommandLine.Option(names = "--format", defaultValue = "csv", description = "Export format")
        private String format;

        @CommandLine.Option(names = "--gender", description = "Filter by gender")
        private String gender;

        @CommandLine.Option(names = "--country", description = "Filter by country")
        private String country;

        @CommandLine.Option(names = "--age-group", description = "Filter by age group")
        private String ageGroup;

        @CommandLine.Option(names = "--min-age", description = "Minimum age")
        private Integer minAge;

        @CommandLine.Option(names = "--max-age", description = "Maximum age")
        private Integer maxAge;

        @CommandLine.Option(names = "--sort-by", description = "Sort field")
        private String sortBy = "createdAt";

        @CommandLine.Option(names = "--order", description = "Sort order")
        private String order = "desc";

        @CommandLine.Option(names = "--output", description = "Output filename")
        private String outputFilename;

        @Override
        public Integer call() throws Exception {
            try {
                if (!"csv".equalsIgnoreCase(format)) {
                    ConsoleFormatter.printError("Only CSV format is supported");
                    ConsoleFormatter.printInfo("Usage: insighta profiles export --format csv");
                    return 1;
                }

                ConsoleFormatter.printLoading("Exporting profiles to CSV...");

                // Build query parameters
                Map<String, Object> params = new HashMap<>();
                params.put("format", "csv");
                if (gender != null && !gender.isBlank()) params.put("gender", gender);
                if (country != null && !country.isBlank()) params.put("country_id", country);
                if (ageGroup != null && !ageGroup.isBlank()) params.put("age_group", ageGroup);
                if (minAge != null) params.put("min_age", minAge);
                if (maxAge != null) params.put("max_age", maxAge);
                params.put("sort_by", sortBy);
                params.put("order", order);

                // Build query string
                StringBuilder queryString = new StringBuilder("/api/profiles/export?");
                params.forEach((k, v) -> queryString.append(k).append("=").append(v).append("&"));
                String path = queryString.toString().replaceAll("&$", "");

                // Get CSV data
                String csvData = ApiClient.getAuthenticated(path, String.class);

                // Generate filename if not provided
                if (outputFilename == null || outputFilename.isBlank()) {
                    String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
                    outputFilename = "profiles_" + timestamp + ".csv";
                }

                // Ensure .csv extension
                if (!outputFilename.endsWith(".csv")) {
                    outputFilename += ".csv";
                }

                // Save to current directory
                try (PrintWriter writer = new PrintWriter(new FileWriter(outputFilename))) {
                    writer.print(csvData);
                }

                ConsoleFormatter.clearLine();
                ConsoleFormatter.printSuccess("Exported to: " + System.getProperty("user.dir") + "/" + outputFilename);

                // Show preview safely
                if (csvData != null && !csvData.isEmpty()) {
                    String[] lines = csvData.split("\n");
                    if (lines.length > 0) {
                        ConsoleFormatter.printInfo("Preview:");
                        System.out.println(lines[0]);
                        if (lines.length > 1) {
                            String previewLine = lines[1];
                            if (previewLine.length() > 100) {
                                previewLine = previewLine.substring(0, 100) + "...";
                            }
                            System.out.println(previewLine + (lines.length > 2 ? "..." : ""));
                        }
                    }
                }

                return 0;

            } catch (ApiException e) {
                ConsoleFormatter.clearLine();
                if (e.getStatusCode() == 403) {
                    ConsoleFormatter.printError("Access denied: Export requires authentication");
                } else if (e.getStatusCode() == 404) {
                    ConsoleFormatter.printError("No data found to export");
                } else if (e.getStatusCode() == 429) {
                    ConsoleFormatter.printError("Rate limit exceeded. Please try again later.");
                } else {
                    ConsoleFormatter.printError("Export failed: " + e.getMessage());
                }
                return 1;
            } catch (Exception e) {
                ConsoleFormatter.clearLine();
                ConsoleFormatter.printError("Failed to export profiles: " + e.getMessage());
                e.printStackTrace();
                return 1;
            }
        }
    }
}