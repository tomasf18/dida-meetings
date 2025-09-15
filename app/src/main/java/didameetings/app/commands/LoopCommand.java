package didameetings.app.commands;

import didameetings.app.domain.ClientContext;
import didameetings.util.Command;

public class LoopCommand implements Command<ClientContext> {
  @Override
  public String id() {
    return "loop";
  }

  @Override
  public void execute(ClientContext clientContext, String[] args) {
    // TODO
  }

  @Override
  public void printUsage() {
    System.out.println("Usage: loop <numIterations>");
  }
}
