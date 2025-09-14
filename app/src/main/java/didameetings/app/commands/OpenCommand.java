package didameetings.app.commands;

import didameetings.util.Command;
import didameetings.app.domain.ClientContext;

public class OpenCommand implements Command<ClientContext> {
    @Override
    public String id() {
        return "open";
    }

    @Override
    public void execute(ClientContext ctx, String[] args) {
        if (args.length > 1) {
            String parameter = args[1];
            System.out.println("open " + parameter);
            try {
                int meetingId = Integer.parseInt(parameter);
                if (ctx.openMeeting(meetingId))
                    System.out.println("meeting with id " + meetingId + " is open.");
                else
                    System.out.println("failed to open " + meetingId);
            } catch (NumberFormatException e) {
                printUsage();
            }
        } else {
            printUsage();
        }
    }

    public void printUsage() {
        System.out.println("usage: open meetingId");
    }
}