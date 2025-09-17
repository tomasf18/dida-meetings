package didameetings.server.application;

import didameetings.core.MeetingManager;
import didameetings.server.domain.DidaMeetingsCommand;

public class CommandExecutor {
    private final MeetingManager meetings;
    private final int maxParticipants;

    public CommandExecutor(MeetingManager meetings, int maxParticipants) {
        this.meetings = meetings;
        this.maxParticipants = maxParticipants;
    }

    public boolean execute(DidaMeetingsCommand cmd) {
        switch (cmd.getAction()) {
            case OPEN:
                return meetings.open(cmd.getMeetingId(), maxParticipants);
            case ADD:
                return meetings.addAndClose(cmd.getMeetingId(), cmd.getParticipantId());
            case TOPIC:
                return meetings.setTopic(cmd.getMeetingId(), cmd.getParticipantId(), cmd.getTopicId());
            case CLOSE:
                return meetings.close(cmd.getMeetingId());
            case DUMP:
                meetings.dump();
                return true;
            default:
                return false;
        }
    }
}
