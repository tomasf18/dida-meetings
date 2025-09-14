package didameetings.app.commands;

import didameetings.app.domain.ClientContext;
import didameetings.util.Command;

public class CloseCommand implements Command<ClientContext> {
  @Override
  public String id() {
    return "close";
  }

  @Override
  public void execute(ClientContext ctx, String[] args) {
    // TODO
  }
}
