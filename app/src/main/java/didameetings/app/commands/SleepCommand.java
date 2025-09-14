package didameetings.app.commands;

import didameetings.app.domain.ClientContext;
import didameetings.util.Command;

public class SleepCommand implements Command<ClientContext> {
  @Override
  public String id() {
    return "sleep";
  }

  @Override
  public void execute(ClientContext ctx, String[] args) {
    // TODO
  }
}
