package didameetings.configs;

import java.util.Arrays;
import java.util.List;

public class ScheduleB implements Schedule {
  private final List<Integer> allParticipants = Arrays.asList(0, 1, 2, 3, 4, 5);
  private final List<Integer> allLearners = Arrays.asList(0, 1, 2, 3, 4, 5);
  private final List<Integer> acceptorsStart = Arrays.asList(0, 1, 2);
  private final List<Integer> acceptorsEnd = Arrays.asList(1, 2, 3, 4, 5);
  private final List<Integer> acceptorsAll = Arrays.asList(0, 1, 2, 3, 4, 5);

  public ScheduleB() {
  }

  public String getScheduleChar() {
    return "B";
  }

  public List<Integer> learners(int ballot) {
    return this.allLearners;
  }

  public List<Integer> acceptors(int ballot) {
    if (ballot < 2)
      return this.acceptorsStart;
    else
      return this.acceptorsEnd;
  }

  public List<Integer> acceptorsInRange(int lowBallot, int highBallot) {
    if (highBallot < 2)
      return this.acceptorsStart;
    else if (lowBallot >= 2)
      return this.acceptorsEnd;
    else
      return this.acceptorsAll;
  }

  public List<Integer> allParticipantsInBallot(int ballot) {
    return this.allParticipants;
  }

  public List<Integer> allParticipants() {
    return this.allParticipants;
  }

  public boolean isAcceptor(int node, int ballot) {
    if (ballot < 2)
      return this.acceptorsStart.contains(node);
    else
      return this.acceptorsEnd.contains(node);
  }

  public int leader(int ballot) {
    if (ballot < 2)
      return ballot;
    else if (ballot < 5)
      return ballot + 1;
    else
      return 5;
  }

  public int quorumSize(int ballot) {
    if (ballot < 2)
      return 2;
    else
      return 3;
  }

  public int quorumSizeInRange(int lowBallot, int highBallot) {
    if (highBallot < 2)
      return 2;
    else if (lowBallot >= 2)
      return 3;
    else
      return this.acceptorsAll.size() / 2 + 1;
  }
}
