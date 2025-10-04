package didameetings.configs;

import java.util.List;

public interface Schedule {

  String getScheduleChar();

  List<Integer> learners(int ballot);

  List<Integer> acceptors(int ballot);

  List<Integer> acceptorsInRange(int lowBallot, int highBallot);

  boolean isAcceptor(int node, int ballot);

  List<Integer> allParticipants();

  List<Integer> allParticipantsInBallot(int ballot);

  int leader(int ballot);

  int quorumSize(int ballot);

  int quorumSizeInRange(int lowBallot, int highBallot);
}
