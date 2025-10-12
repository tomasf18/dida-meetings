package didameetings.server.state;

import java.util.HashSet;
import java.util.Map;
import java.util.HashMap;
import java.util.Set;

public class TopicDependency {
  private final Set<Integer> pendingMeetings = new HashSet<>();
  private final Map<Integer, Set<Integer>> pendingParticipants = new HashMap<>();

  public synchronized void addPendingMeeting(int meetingId) {
    pendingMeetings.add(meetingId);
  }

  public synchronized void removePendingMeeting(int meetingId) {
    pendingMeetings.remove(meetingId);
    notifyAll();
  }

  public synchronized void addPendingParticipant(int meetingId, int participantId) {
    pendingParticipants.computeIfAbsent(meetingId, k -> new HashSet<>()).add(participantId);
  }

  public synchronized void removePendingParticipant(int meetingId, int participantId) {
    Set<Integer> participants = pendingParticipants.get(meetingId);
    if (participants != null) {
      participants.remove(participantId);
      if (participants.isEmpty()) {
        pendingParticipants.remove(meetingId);
      }
    }
    notifyAll();
  }

  private boolean isDependent(int meetingId, int participantId) {
    if (pendingMeetings.contains(meetingId)) {
      return true;
    }
    Set<Integer> participants = pendingParticipants.get(meetingId);
    return participants != null && participants.contains(participantId);
  }

  public synchronized void waitForDependency(int meetingId, int participantId) {
    while (isDependent(meetingId, participantId)) {
      System.out.println("[TopicDependency] waiting for meeting " + meetingId + " and participant " + participantId);
      try {
        wait();
      } catch (InterruptedException e) {
      }
    }
  }
}
