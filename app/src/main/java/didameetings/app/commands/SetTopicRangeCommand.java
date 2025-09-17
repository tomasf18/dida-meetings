package didameetings.app.commands;

import didameetings.app.domain.ClientContext;
import didameetings.util.Command;

public class SetTopicRangeCommand implements Command<ClientContext> {
  @Override
  public String id() {
    return "trange";
  }

  @Override
  public void execute(ClientContext ctx, String[] args) {
    try {
      if (args.length < 2) {
        throw new IllegalArgumentException("Must specify topic range");
      }
      ctx.setTopicRange(Integer.parseInt(args[1]));
      System.out.println("Successfully set topic range " + args[1]);
    } catch (NumberFormatException e) {
      throw new NumberFormatException("Invalid number of meetings specified");
    }
  }

  @Override
  public void printUsage() {
    System.out.println("Usage: trange <topicRange>");
  }
}