package didameetings.configs;

import java.util.*;
import didameetings.configs.Schedule;
import didameetings.configs.ScheduleA;
import didameetings.configs.ScheduleB;

public class ConfigurationScheduler {
    private Schedule s;

    public ConfigurationScheduler() {
        s = new ScheduleA();
    }

    public ConfigurationScheduler(char option) {
        if (option == 'B')
            s = new ScheduleB();
        else
            s = new ScheduleA();
    }

    public void setSchedule(char option) {
        if (option == 'A')
            s = new ScheduleA();
        else if (option == 'B')
            s = new ScheduleB();
    }

    public List<Integer> learners(int ballot) {
        return s.learners(ballot);
    }

    public List<Integer> acceptors(int ballot) {
        return s.acceptors(ballot);
    }

    public List<Integer> acceptorsInRange(int low_ballot, int high_ballot) {
        return s.acceptorsInRange(low_ballot, high_ballot);
    }

    public boolean isacceptor(int node, int ballot) {
        return s.isAcceptor(node, ballot);
    }

    public Integer leader(int ballot) {
        return s.leader(ballot);
    }

    public List<Integer> allParticipantsInBallot(int ballot) {
        return s.allParticipantsInBallot(ballot);
    }

    public List<Integer> allParticipants() {
        return s.allParticipants();
    }

    public int quorumSize(int ballot) {
        return s.quorumSize(ballot);
    }
}
