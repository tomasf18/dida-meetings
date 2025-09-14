package didameetings.app.commands;

import didameetings.app.domain.ClientContext;
import didameetings.util.Command;

public class OpenCommand implements Command<ClientContext> {
  @Override
  public String id() {
    return "open";
  }

  @Override
  public void execute(ClientContext ctx, String[] args) {
    // TODO
  }
}
