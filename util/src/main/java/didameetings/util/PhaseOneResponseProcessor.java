package didameetings.util;

import didameetings.DidaMeetingsPaxos;
import didameetings.configs.Schedule;

import java.util.ArrayList;

public class PhaseOneResponseProcessor extends GenericResponseProcessor<DidaMeetingsPaxos.PhaseOneReply> {
  private Schedule scheduler;
  private boolean accepted;
  private int value;
  private int valBallot; // write timestamp of the value (when a process receives a Promise(timestamp/ballot), and it already has acceepted a value in the past, it should send that value and the associated timestamp/ballot, and this is valBallot)
  private int maxBallot;
  private int lowBallot;
  private int highBallot;

  public PhaseOneResponseProcessor(Schedule s, int l, int h) {
    // System.out.println("Phase 1 processor constructor with lowBallot =" + l + "
    // highBallot = " + h);
    this.accepted = true;
    this.value = -1;
    this.valBallot = -1;
    this.maxBallot = -1;
    this.lowBallot = l;  // completedBallot of the proposer
    this.highBallot = h; // current ballot of the proposer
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
    if (last_response.getAccepted() == false) { // happens if "ballotFromProposer < this.serverContext.getCurrentBallot()" is false on the acceptor side
      System.out.println("[PhaseOneBogusProcessor] Received NACK from serverId=" + last_response.getServerId() + " with maxBallot=" + last_response.getMaxBallot());
      System.out.println("[PhaseOneBogusProcessor] Giving up the leadership for now");
      this.accepted = false;
      if (last_response.getMaxBallot() > this.maxBallot) { // last_response.getMaxBallot() is the currentBallot of the acceptor which sent this response
        this.maxBallot = last_response.getMaxBallot();
      }
      return true; // stop waiting for more responses, we already know we lost the leadership for some other process with higher ballot (this.done on GenericResponseCollector becomes true)
    } else if (last_response.getValue() > 0) { // if last_response.getValue() > 0, then this means that this acceptor has already accepted a value for this instance
      System.out.println("[PhaseOneBogusProcessor] Received ACK for Paxos instance " + last_response.getInstance() + " from serverId=" + last_response.getServerId() + " with value=" + this.value + ", valBallot=" + this.valBallot + ", maxBallot=" + last_response.getMaxBallot());
      if (last_response.getValBallot() > this.valBallot) { // we must be sure to take the value with the highest timestamp/ballot from the acceptors' responses
        this.value = last_response.getValue();
        this.valBallot = last_response.getValBallot();
      }
      return false; // continue waiting for more responses until quorum is reached (this.done on GenericResponseCollector remains false until quorum is reached)
    } else {
      System.out.println("[PhaseOneBogusProcessor] Received ACK for Paxos instance " + last_response.getInstance() + " from serverId=" + last_response.getServerId() + " with value=" + this.value + ", valBallot=" + this.valBallot + ", maxBallot=" + last_response.getMaxBallot());
      return false; // continue waiting for more responses until quorum is reached (this.done on GenericResponseCollector remains false until quorum is reached)
    }
  }
}
