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
        if (args.length > 2) {
            String parameter1 = args[1];
            String parameter2 = args[2];
            if (parameter1 != null && parameter2 != null) {
                System.out.println("add " + parameter1 + " " + parameter2);
                try {
                    int meetingId = Integer.parseInt(parameter1);
                    int participantId = Integer.parseInt(parameter2);
                    if (ctx.addParticipantToMeeting(meetingId, participantId))
                        System.out.println(
                                "participant " + participantId + " added to meeting with id " + meetingId + ".");
                    else
                        System.out.println(
                                "failed to add  participant " + participantId + " to meeting with id " + meetingId
                                        + ".");
                } catch (NumberFormatException e) {
                    printUsage();
                }
            } else {
                printUsage();
            }
        }
    }

    public void printUsage() {
        System.out.println("usage: add meetingId participantId");
    }
}