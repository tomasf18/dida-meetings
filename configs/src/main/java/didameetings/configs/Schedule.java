package didameetings.configs;

import java.util.*;

public abstract class Schedule {

    abstract List<Integer> learners(int ballot);

    abstract List<Integer> acceptors(int ballot);

    abstract List<Integer> acceptorsInRange(int low_ballot, int high_ballot);

    abstract boolean isAcceptor(int node, int ballot);

    abstract List<Integer> allParticipants();

    abstract List<Integer> allParticipantsInBallot(int ballot);

    abstract int leader(int ballot);

    abstract int quorumSize(int ballot);
}
