package didameetings.configs;

import java.util.List;
import java.util.Map;

public class ScheduleC implements Schedule {

  /**
   * Config 0 : {(0, P A L), (1, A L), (2, A L), (3, A L), (4, A L), (5, A L), (6, L), (7, L), (8, L), (9, L)}
   * Config 1 : {(0, L), (1, P A L), (2, A L), (3, A L), (4, A L), (5, A L), (6, A L), (7, L), (8, L), (9, L)}
   * Config 2 : {(0, L), (1, L), (2, P A L), (3, A L), (4, A L), (5, A L), (6, A L), (7, L), (8, L), (9, L)}
   * Config 3 : {(0, L), (1, L), (2, L), (3, P A L), (4, A L), (5, L), (6, A L), (7, A L), (8, L), (9, L)}
   * Config 4 : {(0, A L), (1, L), (2, L), (3, L), (4, P A L), (5, A L), (6, A L), (7, A L), (8, A L), (9, L)}
   * Config 5 : {(0, L), (1, A L), (2, L), (3, L), (4, L), (5, P A L), (6, A L), (7, L), (8, L), (9, L)}
   * Config 6 : {(0, L), (1, L), (2, A L), (3, A L), (4, L), (5, L), (6, P A L), (7, L), (8, L), (9, A L)}
   * Config 7 : {(0, L), (1, L), (2, L), (3, L), (4, L), (5, L), (6, L), (7, P A L), (8, A L), (9, A L)}
   */


  private static final Map<Integer, Integer> LEADERS = Map.of(
      0, 0,
      1, 1,
      2, 2,
      3, 3,
      4, 4,
      5, 5,
      6, 6,
      7, 7
  );

  private static final Map<Integer, List<Integer>> ACCEPTORS = Map.of(
      0, List.of(0,1,2,3,4,5),
      1, List.of(1,2,3,4,5,6),
      2, List.of(2,3,4,5,6),
      3, List.of(3,4,6,7),
      4, List.of(0,4,5,6,7,8),
      5, List.of(1,5,6),
      6, List.of(2,3,6,9),
      7, List.of(7,8,9)
  );

  private static final List<Integer> ALL_NODES = List.of(0,1,2,3,4,5,6,7,8,9);

  @Override
  public String getScheduleChar() {
    return "C";
  }

  @Override
  public List<Integer> learners(int ballot) {
    return ALL_NODES;
  }

  @Override
  public List<Integer> acceptors(int ballot) {
    return ACCEPTORS.getOrDefault(ballot, List.of());
  }

  @Override
  public List<Integer> acceptorsInRange(int lowBallot, int highBallot) {
    return ALL_NODES.stream()
        .filter(n -> {
          for (int b = lowBallot; b <= highBallot; b++) {
            if (isAcceptor(n, b)) return true;
          }
          return false;
        })
        .toList();
  }

  @Override
  public boolean isAcceptor(int node, int ballot) {
    return acceptors(ballot).contains(node);
  }

  @Override
  public List<Integer> allParticipants() {
    return ALL_NODES;
  }

  @Override
  public List<Integer> allParticipantsInBallot(int ballot) {
    return ALL_NODES;
  }

  @Override
  public int leader(int ballot) {
    return LEADERS.getOrDefault(ballot, 0);
  }

  @Override
  public int quorumSize(int ballot) {
    return (acceptors(ballot).size() / 2) + 1;
  }
}
