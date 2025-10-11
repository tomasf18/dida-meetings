package didameetings.server.domain;

public class DidaMeetingsCommand {
  private DidaMeetingsAction action;
  private int meetingId;
  private int participantId;
  private int topicId;

  public DidaMeetingsCommand(DidaMeetingsAction commandType) {
    this.action = commandType;
    this.meetingId = 0;
    this.participantId = 0;
    this.topicId = -1;
  }

  public DidaMeetingsCommand(DidaMeetingsAction commandType, int meetingId) {
    this.action = commandType;
    this.meetingId = meetingId;
    this.participantId = 0;
    this.topicId = -1;
  }

  public DidaMeetingsCommand(DidaMeetingsAction commandType, int meetingId, int participantId) {
    this.action = commandType;
    this.meetingId = meetingId;
    this.participantId = participantId;
    this.topicId = -1;
  }

  public DidaMeetingsCommand(DidaMeetingsAction commandType, int meetingId, int participantId, int topicId) {
    this.action = commandType;
    this.meetingId = meetingId;
    this.participantId = participantId;
    this.topicId = topicId;
  }

  // Getter methods for all fields
  public DidaMeetingsAction getAction() {
    return this.action;
  }

  public int getMeetingId() {
    return this.meetingId;
  }

  public int getParticipantId() {
    return this.participantId;
  }

  public int getTopicId() {
    return this.topicId;
  }

  @Override
  public boolean equals(Object obj) {
    if (this == obj) return true;
    if (obj == null || getClass() != obj.getClass()) return false;

    DidaMeetingsCommand that = (DidaMeetingsCommand) obj;

    if (meetingId != that.meetingId) return false;
    if (participantId != that.participantId) return false;
    if (topicId != that.topicId) return false;
    return action == that.action;
  }
}
