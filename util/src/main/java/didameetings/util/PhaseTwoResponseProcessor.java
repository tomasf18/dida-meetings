package didameetings.util;

import didameetings.DidaMeetingsPaxos;

import java.util.ArrayList;

public class PhaseTwoResponseProcessor extends GenericResponseProcessor<DidaMeetingsPaxos.PhaseTwoReply> {
  private boolean accepted;
  private int maxballot;

  public PhaseTwoResponseProcessor() {
    this.accepted = true;
    this.maxballot = 0;
  }

  public boolean getAccepted() {
    return this.accepted;
  }

  public int getMaxballot() {
    return this.maxballot;
  }

  public synchronized boolean onNext(ArrayList<DidaMeetingsPaxos.PhaseTwoReply> all_responses,
                                     DidaMeetingsPaxos.PhaseTwoReply last_response) {
    if (last_response.getAccepted() == false) {
      this.accepted = false;
      if (last_response.getMaxBallot() > this.maxballot)
        this.maxballot = last_response.getMaxBallot();
      return true;
    }
    else
      return false;
  }
}
