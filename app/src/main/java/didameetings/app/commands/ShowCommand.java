package didameetings.app.commands;

import didameetings.app.domain.ClientContext;
import didameetings.util.Command;

public class ShowCommand implements Command<ClientContext> {
  @Override
  public String id() {
    return "show";
  }

  @Override
  public void execute(ClientContext ctx, String[] args) {
    // TODO
  }
}
