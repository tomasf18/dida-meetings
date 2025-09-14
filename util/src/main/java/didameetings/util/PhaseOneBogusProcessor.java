package didameetings.util;

import java.util.ArrayList;
import java.util.Hashtable;

import didameetings.DidaMeetingsPaxos;
import didameetings.DidaMeetingsPaxosServiceGrpc;

import didameetings.configs.ConfigurationScheduler;
import didameetings.configs.Schedule;

public class PhaseOneBogusProcessor extends GenericResponseProcessor<DidaMeetingsPaxos.PhaseOneReply> {
    private Schedule scheduler;
    private boolean accepted;
    private int value;
    private int valballot;
    private int maxballot;
    private int low_ballot;
    private int high_ballot;

    public PhaseOneBogusProcessor(Schedule s, int l, int h) {
        // System.out.println("Phase 1 processor constructor with low_ballot =" + l + "
        // high_ballot = " + h);
        this.accepted = true;
        this.value = -1;
        this.valballot = -1;
        this.maxballot = -1;
        this.low_ballot = l;
        this.high_ballot = h;
        this.scheduler = s;
    }

    public boolean getAccepted() {
        return this.accepted;
    }

    public int getValue() {
        return this.value;
    }

    public int getValballot() {
        return this.valballot;
    }

    public int getMaxballot() {
        return this.maxballot;
    }

    public synchronized boolean onNext(ArrayList<DidaMeetingsPaxos.PhaseOneReply> all_responses,
            DidaMeetingsPaxos.PhaseOneReply last_response) {
        this.maxballot = last_response.getMaxBallot();
        this.value = last_response.getValue();
        this.valballot = last_response.getValBallot();
        return true;
    }
}
