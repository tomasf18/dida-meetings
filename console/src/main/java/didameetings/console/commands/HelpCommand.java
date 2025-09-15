package didameetings.console.commands;

import didameetings.console.domain.ConsoleContext;
import didameetings.util.Command;

public class HelpCommand implements Command<ConsoleContext> {
  @Override
  public String id() {
    return "help";
  }

  @Override
  public void execute(ConsoleContext ctx, String[] args) {
    System.out.println("""
        \thelp
        \tballot <ballotNumber> <replicaId>
        \tdebug [mode: freeze | unfreeze | slow-mode-on | slow-mode-off | crash] <replicaId>
        \texit
        """);
  }

  @Override
  public void printUsage() {
  }
}
