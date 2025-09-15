package didameetings.app.domain;

import didameetings.core.Meeting;

import java.util.HashMap;
import java.util.Map;

public class ClientMeetingManager {
  public static final int MAX_PARTICIPANTS = 10;

  private final Map<Integer, Meeting> openMeetings = new HashMap<>();
  private final Map<Integer, Meeting> closedMeetings = new HashMap<>();

  // TODO: Implement Random Mode

  // Getters and Setters

  public Map<Integer, Meeting> getOpenMeetings() {
    return openMeetings;
  }

  public Map<Integer, Meeting> getClosedMeetings() {
    return closedMeetings;
  }
}
