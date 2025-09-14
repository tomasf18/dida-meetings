package didameetings.app.commands;

import didameetings.app.domain.ClientContext;
import didameetings.util.Command;

public class AddCommand implements Command<ClientContext> {
  @Override
  public String id() {
    return "add";
  }

  @Override
  public void execute(ClientContext ctx, String[] args) {
    // TODO
  }
}
