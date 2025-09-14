package didameetings.app.commands;

import didameetings.app.domain.ClientContext;
import didameetings.util.Command;

public class TopicCommand implements Command<ClientContext> {
  @Override
  public String id() {
    return "topic";
  }

  @Override
  public void execute(ClientContext ctx, String[] args) {
    // TODO
  }
}
