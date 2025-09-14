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
        if (args.length > 1) {
            String parameter = args[1];
            System.out.println("close " + parameter);
            try {
                int meetingId = Integer.parseInt(parameter);
                if (ctx.closeMeeting(meetingId))
                    System.out.println("meeting with id " + meetingId + " is closed.");
                else
                    System.out.println("failed to close " + meetingId);
            } catch (NumberFormatException e) {
                printUsage();
            }
        } else
            printUsage();
    }

    public void printUsage() {
        System.out.println("usage: close meetingId");
    }
}