package didameetings.util;

import didameetings.DidaMeetingsPaxos;

import java.util.ArrayList;

public class PhaseTwoResponseProcessor extends GenericResponseProcessor<DidaMeetingsPaxos.PhaseTwoReply> {
  private boolean accepted;
  private int maxballot;
  private int quorum;
  private int responses;

  public PhaseTwoResponseProcessor(int q) {
    this.accepted = true;
    this.maxballot = 0;
    this.quorum = q;
    this.responses = 0;
  }

  public boolean getAccepted() {
    return this.accepted;
  }

  public int getMaxballot() {
    return this.maxballot;
  }

  public synchronized boolean onNext(ArrayList<DidaMeetingsPaxos.PhaseTwoReply> all_responses,
                                     DidaMeetingsPaxos.PhaseTwoReply last_response) {
    this.responses++;
    if (last_response.getAccepted() == false) {
      this.accepted = false;
      if (last_response.getMaxBallot() > this.maxballot)
        this.maxballot = last_response.getMaxBallot();
      return true;
    } //else if (responses >= quorum)
      //return true; // in GenericResponseCollector, we already see if quorum is reached, so is this really needed?
    else
      return false;
  }
}
