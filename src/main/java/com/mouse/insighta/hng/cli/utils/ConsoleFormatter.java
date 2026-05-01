package com.mouse.insighta.hng.cli.utils;

import org.fusesource.jansi.Ansi;
import org.fusesource.jansi.AnsiConsole;

import static org.fusesource.jansi.Ansi.ansi;

public class ConsoleFormatter {

    // Spinner animation frames
    private static final String[] SPINNER_FRAMES = {"⠋", "⠙", "⠹", "⠸", "⠼", "⠴", "⠦", "⠧", "⠇", "⠏"};
    private static int spinnerIndex = 0;
    private static String currentLoadingMessage = null;
    private static Thread spinnerThread = null;

    static {
        AnsiConsole.systemInstall();
    }

    /**
     * Print success message in green
     */
    public static void printSuccess(String message) {
        clearLine();
        System.out.println(ansi().fg(Ansi.Color.GREEN).a("✅ " + message).reset());
    }

    /**
     * Print error message in red
     */
    public static void printError(String message) {
        clearLine();
        System.err.println(ansi().fg(Ansi.Color.RED).a("❌ " + message).reset());
    }

    /**
     * Print warning message in yellow
     */
    public static void printWarning(String message) {
        clearLine();
        System.out.println(ansi().fg(Ansi.Color.YELLOW).a("⚠️ " + message).reset());
    }

    /**
     * Print info message in cyan
     */
    public static void printInfo(String message) {
        clearLine();
        System.out.println(ansi().fg(Ansi.Color.CYAN).a("ℹ️ " + message).reset());
    }

    /**
     * Print loading message with animated spinner
     * This starts a background thread that updates the spinner animation
     */
    public static void printLoading(String message) {
        // Stop any existing spinner
        stopSpinner();

        currentLoadingMessage = message;
        spinnerIndex = 0;

        // Start spinner animation in background thread
        spinnerThread = new Thread(() -> {
            try {
                while (spinnerThread != null && !spinnerThread.isInterrupted()) {
                    String frame = SPINNER_FRAMES[spinnerIndex % SPINNER_FRAMES.length];
                    System.out.print("\r" + ansi().fg(Ansi.Color.BLUE).a("📊 " + message + " " + frame).reset());
                    spinnerIndex++;
                    Thread.sleep(80); // Update every 80ms for smooth animation
                }
            } catch (InterruptedException e) {
                // Thread interrupted, exit gracefully
                Thread.currentThread().interrupt();
            }
        });
        spinnerThread.setDaemon(true);
        spinnerThread.start();
    }

    /**
     * Clear the current line (useful for removing loading messages)
     */
    public static void clearLine() {
        stopSpinner();
        System.out.print("\r" + " ".repeat(100) + "\r");
        System.out.flush();
    }

    /**
     * Stop the spinner animation
     */
    private static void stopSpinner() {
        if (spinnerThread != null && spinnerThread.isAlive()) {
            spinnerThread.interrupt();
            try {
                spinnerThread.join(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            spinnerThread = null;
        }
        currentLoadingMessage = null;
        spinnerIndex = 0;
    }

    /**
     * Print header message in bold magenta
     */
    public static void printHeader(String message) {
        clearLine();
        System.out.println(ansi().fg(Ansi.Color.MAGENTA).bold().a("\n" + message).reset());
    }

    /**
     * Print separator line
     */
    public static void printSeparator() {
        System.out.println(ansi().fg(Ansi.Color.WHITE).a("─".repeat(80)).reset());
    }

    /**
     * Print a blank line
     */
    public static void printBlankLine() {
        System.out.println();
    }

    /**
     * Print debug message (only shows if DEBUG mode is enabled)
     * Using a lighter color (BRIGHT_WHITE or default) instead of dim()
     */
    public static void printDebug(String message) {
        boolean debug = Boolean.parseBoolean(System.getenv().getOrDefault("INSIGHTA_DEBUG", "false"));
        if (debug) {
            // Use BRIGHT_WHITE with a lighter feel, or just CYAN for debug
            System.out.println(ansi().fg(Ansi.Color.CYAN).a("🔍 " + message).reset());
        }
    }

    /**
     * Print a formatted table row with colors
     */
    public static void printTableRow(String... columns) {
        StringBuilder row = new StringBuilder();
        for (String col : columns) {
            row.append(String.format("│ %-20s ", col));
        }
        row.append("│");
        System.out.println(row.toString());
    }

    /**
     * Print a progress bar
     *
     * @param current Current progress value
     * @param total Total value
     * @param width Width of the progress bar in characters
     */
    public static void printProgressBar(int current, int total, int width) {
        if (total <= 0) return;

        int progress = (current * width) / total;
        StringBuilder bar = new StringBuilder("\r");

        bar.append(ansi().fg(Ansi.Color.CYAN).a("[").reset());

        for (int i = 0; i < width; i++) {
            if (i < progress) {
                bar.append(ansi().fg(Ansi.Color.GREEN).a("=").reset());
            } else if (i == progress) {
                bar.append(ansi().fg(Ansi.Color.YELLOW).a(">").reset());
            } else {
                bar.append(" ");
            }
        }

        bar.append(ansi().fg(Ansi.Color.CYAN).a("]").reset());
        bar.append(String.format(" %d%%", (current * 100) / total));

        System.out.print(bar.toString());

        if (current >= total) {
            System.out.println();
        }
    }

    /**
     * Print a colored status badge
     */
    public static void printBadge(String text, String color) {
        Ansi.Color ansiColor;
        switch (color.toLowerCase()) {
            case "green":
                ansiColor = Ansi.Color.GREEN;
                break;
            case "red":
                ansiColor = Ansi.Color.RED;
                break;
            case "yellow":
                ansiColor = Ansi.Color.YELLOW;
                break;
            case "blue":
                ansiColor = Ansi.Color.BLUE;
                break;
            default:
                ansiColor = Ansi.Color.CYAN;
        }

        System.out.print(ansi().fg(ansiColor).a("[" + text + "]").reset());
    }
}