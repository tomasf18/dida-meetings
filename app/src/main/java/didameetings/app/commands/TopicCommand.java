package didameetings.app.commands;

import didameetings.app.domain.ClientContext;
import didameetings.util.Command;

public class TopicCommand implements Command<ClientContext> {
    @Override
    public String id() {
        return "topic";
    }

    @Override
    public void execute(ClientContext ctx, String[] args) {
        if (args.length > 3) {
            System.out.println("topic " + args[1] + " " + args[2] + " " + args[3]);
            try {
                int meetingId = Integer.parseInt(args[1]);
                int participantId = Integer.parseInt(args[2]);
                int topicId = Integer.parseInt(args[3]);
                if (ctx.associateParticipantWithTopic(meetingId, participantId, topicId))
                    System.out.println(
                            "added topic " + topicId + " to participant " + participantId + " in meeting  "
                                    + meetingId);
                else
                    System.out.println(
                            "failed to add topic " + topicId + " to participant " + participantId + " in meeting "
                                    + meetingId);
            } catch (NumberFormatException e) {
                printUsage();
            }
        } else
            printUsage();
    }

    public void printUsage() {
        System.out.println("usage: topic meetingId participantId topicId");
    }
}