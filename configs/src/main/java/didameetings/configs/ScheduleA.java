package didameetings.configs;

import java.util.*;
import didameetings.configs.Schedule;

public class ScheduleA extends Schedule {
    private List<Integer> allParticipants = Arrays.asList(0, 1, 2);
    private List<Integer> allLearners = Arrays.asList(0, 1, 2);
    private List<Integer> allAcceptors = Arrays.asList(0, 1, 2);

    public ScheduleA() {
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
        int leader = ballot % 3;

        return leader;
    }

    public int quorumSize(int ballot) {
        return 2;
    }
}
