package didameetings.app.commands;

import didameetings.app.domain.ClientContext;
import didameetings.util.Command;

public class SetRandomModeCommand implements Command<ClientContext> {
  @Override
  public String id() {
    return "random-mode";
  }

  @Override
  public void execute(ClientContext ctx, String[] args) {
    ctx.setInteractiveMode(false);

    try {
      int numIterations = Integer.parseInt(args[1]);
      ctx.setNumIterations(numIterations);
      System.out.println("Successfully set num iterations " + numIterations);
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException("numIterations must be an integer");
    }
  }

  @Override
  public void printUsage() {
    // This is a non-interactive command
    System.out.println("Usage: random-mode=<numIterations>");
  }
}