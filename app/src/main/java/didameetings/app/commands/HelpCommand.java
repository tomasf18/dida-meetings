package didameetings.app.commands;

import didameetings.app.domain.ClientContext;
import didameetings.util.Command;

public class HelpCommand implements Command<ClientContext> {
  @Override
  public String id() {
    return "help";
  }

  @Override
  public void execute(ClientContext ctx, String[] args) {
    System.out.println("""
        \thelp
        \topen <meeting_id>
        \tclose <meeting_id>
        \tadd <meeting_id> <participant_id>
        \ttopic <meeting_id> <participant_id> <topic_id>
        \tshow
        \tloop <iterations>
        \tmrange <meeting_range>
        \tprange <participant_range>
        \ttrange <topic_range>
        \tsleep <sleep_range>
        \texit
    """);
  }
}
