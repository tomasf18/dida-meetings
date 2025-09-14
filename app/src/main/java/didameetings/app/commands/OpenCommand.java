package didameetings.app.commands;

import didameetings.util.Command;
import didameetings.app.domain.ClientContext;

public class OpenCommand implements Command<ClientContext> {
  @Override
  public String id() { return "open"; }

  @Override
  public void execute(ClientContext ctx, String[] args) {
    // TODO
  }
}
