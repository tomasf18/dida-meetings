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
            \topen <meetingId>
            \tclose <meetingId>
            \tadd <meetingId> <participantId>
            \ttopic <meetingId> <participantId> <topicId>
            \tshow
            \tloop <numberOfIterations>
            \tmrange <meetingRange>
            \tprange <participantRange>
            \ttrange <topicRange>
            \texit
        """);
  }

  @Override
  public void printUsage() {
  }
}
