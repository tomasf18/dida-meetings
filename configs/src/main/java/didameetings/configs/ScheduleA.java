package didameetings.configs;

import java.util.Arrays;
import java.util.List;

public class ScheduleA implements Schedule {
  private final List<Integer> allParticipants = Arrays.asList(0, 1, 2);
  private final List<Integer> allLearners = Arrays.asList(0, 1, 2);
  private final List<Integer> allAcceptors = Arrays.asList(0, 1, 2);

  public ScheduleA() {
  }

  public String getScheduleChar() {
    return "A";
  }

  public List<Integer> learners(int ballot) {
    return this.allLearners;
  }

  public List<Integer> acceptors(int ballot) {
    return this.allAcceptors;
  }

  public boolean isAcceptor(int node, int ballot) {
    return this.allAcceptors.contains(node);
  }

  public List<Integer> acceptorsInRange(int low_ballot, int high_ballot) {
    return this.allAcceptors;
  }

  public List<Integer> allParticipantsInBallot(int ballot) {
    return this.allParticipants;
  }

  public List<Integer> allParticipants() {
    return this.allParticipants;
  }

  public int leader(int ballot) {
    return ballot % 3;
  }

  public int quorumSize(int ballot) {
    return 2;
  }

  public int quorumSizeInRange(int lowBallot, int highBallot) {
    return 2;
  }
}
