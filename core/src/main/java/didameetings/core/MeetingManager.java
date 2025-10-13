package didameetings.core;

import java.util.Hashtable;
import java.util.Iterator;
import java.util.List;

public class MeetingManager {
  private Hashtable<Integer, Meeting> meetings;

  public MeetingManager() {
    this.meetings = new Hashtable<Integer, Meeting>();
  }

  public boolean open(int meetingId, int max) {
    Meeting newMeeting = this.meetings.get(meetingId);

    if (newMeeting != null)
      return false;

    newMeeting = new Meeting(meetingId, max);
    this.meetings.put(meetingId, newMeeting);
    return true;
  }

  public boolean add(int meetingId, int participantId) {
    Meeting meeting = this.meetings.get(meetingId);

    if (meeting == null || meeting.isClosed())
      return false;

    return meeting.add(participantId);
  }

  public boolean setTopic(int meetingId, int participantId, int topicId) {
    Meeting meeting = this.meetings.get(meetingId);

    if (meeting == null)
      return false;

    return meeting.setTopic(participantId, topicId);
  }

  /* Add a participant and close the meeting if it's full */
  public boolean addAndClose(int meetingId, int participantId) {
    Meeting meeting = this.meetings.get(meetingId);

    if (meeting != null && !meeting.isClosed()) {
      meeting.add(participantId);
      if (meeting.size() == meeting.max()) {
        // Reuse the close logic from the close() method for consistency
        close(meetingId);
      }
      return true;
    } else
      return false;
  }

  public boolean close(int meetingId) {
    Meeting meeting = this.meetings.get(meetingId);

    if (meeting == null)
      return false;

    if (meeting.isClosed())
      return true;

    else {
      meeting.close();
      return true;
    }
  }

  public Iterator<Integer> participantsWithTopic(int meetingId) {
    Meeting meeting = this.meetings.get(meetingId);

    return meeting == null ? null : meeting.participantsWithTopic();
  }

  public Iterator<Integer> participantsWithoutTopic(int meetingId) {
    Meeting meeting = this.meetings.get(meetingId);

    return meeting == null ? null : meeting.participantsWithoutTopic();
  }

  public boolean isMeetingOpen(int meetingId) {
    Meeting meeting = this.meetings.get(meetingId);
    return doesMeetingExist(meetingId) && !meeting.isClosed();
  }

  public boolean isParticipantInMeeting(int meetingId, int participantId) {
    Meeting meeting = this.meetings.get(meetingId);
    return doesMeetingExist(meetingId) && meeting.getParticipant(participantId) != null;
  }

  public boolean doesMeetingExist(int meetingId) {
    return this.meetings.get(meetingId) != null;
  }

  public int getTopicFromParticipantInMeeting(int meetingId, int participantId) {
    Meeting meeting = this.meetings.get(meetingId);
    if (meeting == null) return -1;
    Participant p = meeting.getParticipant(participantId);
    if (p == null) return -1;
    return p.getTopic();
  }

  public boolean dump() {

    System.out.println("\n ----------- Open meetings ----------- \n");

    printMeetings(false);

    System.out.println("\n ----------- Closed meetings ----------- \n");

    printMeetings(true);

    System.out.println("\n -----------    done     ----------- \n");

    return true;
  }

  private void printMeetings(boolean closed) {
    List<Integer> filteredIds = this.meetings.keySet().stream()
        .filter(id -> {
          Meeting m = this.meetings.get(id);
          return m != null && m.isClosed() == closed;
        })
        .toList();

    for (int meetingId : filteredIds) {
      Meeting m = this.meetings.get(meetingId);

      System.out.println("\n\t Meeting " + meetingId);

      System.out.println("\n\t\t with topic: ");
      Iterator<Integer> plist = m.participantsWithTopic();
      while (plist.hasNext()) {
        int participantId = plist.next();
        int topic = m.getTopic(participantId);
        System.out.println("\n\t\t\t(" + participantId + "," + topic + ") ");
      }

      System.out.println("\n\t\t without topic: ");
      plist = m.participantsWithoutTopic();
      while (plist.hasNext()) {
        int participantId = plist.next();
        System.out.println("\n\t\t\t(" + participantId + ") ");
      }
    }
  }
}
