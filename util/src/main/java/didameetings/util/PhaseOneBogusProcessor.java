package didameetings.util;

import didameetings.DidaMeetingsPaxos;
import didameetings.configs.Schedule;

import java.util.ArrayList;

public class PhaseOneBogusProcessor extends GenericResponseProcessor<DidaMeetingsPaxos.PhaseOneReply> {
  private Schedule scheduler;
  private boolean accepted;
  private int value;
  private int valBallot; // write timestamp of the value (when a process receives a Promise(timestamp/ballot), and it already has acceepted a value in the past, it should send that value and the associated timestamp/ballot, and this is valBallot)
  private int maxBallot;
  private int lowBallot;
  private int highBallot;

  public PhaseOneBogusProcessor(Schedule s, int l, int h) {
    // System.out.println("Phase 1 processor constructor with lowBallot =" + l + "
    // highBallot = " + h);
    this.accepted = true;
    this.value = -1;
    this.valBallot = -1;
    this.maxBallot = -1;
    this.lowBallot = l;
    this.highBallot = h;
    this.scheduler = s;
  }

  public boolean getAccepted() {
    return this.accepted;
  }

  public int getValue() {
    return this.value;
  }

  public int getValballot() {
    return this.valBallot;
  }

  public int getMaxballot() {
    return this.maxBallot;
  }

  public synchronized boolean onNext(ArrayList<DidaMeetingsPaxos.PhaseOneReply> all_responses,
                                     DidaMeetingsPaxos.PhaseOneReply last_response) {
    this.maxBallot = last_response.getMaxBallot();
    this.value = last_response.getValue();
    this.valBallot = last_response.getValBallot();
    return true;
  }
}
