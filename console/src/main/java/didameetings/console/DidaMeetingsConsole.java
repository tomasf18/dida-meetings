package didameetings.console;

import didameetings.console.commands.DebugCommand;
import didameetings.console.commands.HelpCommand;
import didameetings.console.commands.NewBallotCommand;
import didameetings.console.domain.ConsoleContext;
import didameetings.util.CommandProcessor;

import java.util.List;

public class DidaMeetingsConsole {
  public static void main(String[] args) {
    CommandProcessor<ConsoleContext> commandProcessor = new CommandProcessor<>(List.of(
        new HelpCommand(),
        new DebugCommand(),
        new NewBallotCommand()
    ), "Console");

    ConsoleContext context = new ConsoleContext(args);
    context.setup();

    commandProcessor.parseInteractiveCommands(context);

    context.terminate();
  }
}
