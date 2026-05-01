package com.mouse.insighta.hng.cli;



import com.mouse.insighta.hng.cli.commands.LoginCommand;
import com.mouse.insighta.hng.cli.commands.LogoutCommand;
import com.mouse.insighta.hng.cli.commands.ProfilesCommand;
import com.mouse.insighta.hng.cli.commands.WhoamiCommand;
import picocli.CommandLine;
import picocli.CommandLine.Command;

@Command(
        name = "insighta",
        version = "1.0.0",
        description = "Insighta Labs+ CLI - Profile Intelligence Platform",
        subcommands = {
                LoginCommand.class,
                LogoutCommand.class,
                WhoamiCommand.class,
                ProfilesCommand.class,
                CommandLine.HelpCommand.class
        },
        mixinStandardHelpOptions = true
)
public class InsightaCLI implements Runnable {

    @CommandLine.Spec
    CommandLine.Model.CommandSpec spec;

    @Override
    public void run() {
        if (spec.commandLine().getParseResult().subcommand() == null) {
            spec.commandLine().usage(System.out);
        }
    }

    public static void main(String[] args) {
        int exitCode = new CommandLine(new InsightaCLI())
                .setExecutionStrategy(new CommandLine.RunAll())
                .execute(args);
        System.exit(exitCode);
    }
}
