package didameetings.util;

import java.util.ArrayList;

public class GenericResponseCollector<T> {
  private final GenericResponseProcessor<T> processor;
  private final ArrayList<T> collected_responses = new ArrayList<>();
  private int received;
  private int pending;
  private boolean done;

  public GenericResponseCollector(int maxResponses) {
    this.processor = null;
    this.received = 0;
    this.pending = maxResponses;
    this.done = false;
  }

  public GenericResponseCollector(int maxResponses, GenericResponseProcessor<T> p) {
    this.processor = p;
    this.received = 0;
    this.pending = maxResponses;
    this.done = false;
  }

  public ArrayList<T> getCollectedResponses() {
    return collected_responses;
  }

  public synchronized void addResponse(T resp) {
    if (!this.done) {
      collected_responses.add(resp);
      if (this.processor != null)
        this.done = this.processor.onNext(this.collected_responses, resp);
    }
    this.received++;
    this.pending--;
    if (this.pending == 0) {
      this.done = true;
    }
    notifyAll(); // notify waiting threads that received count has changed
  }

  public synchronized void addNoResponse() {
    this.pending--;
    if (this.pending == 0) {
      this.done = true;
    }
    notifyAll();
  }

  public synchronized void waitForQuorum(int quorum) {
    while ((!this.done) && (this.received < quorum)) { // the loop ends when either done becomes true (e.g., because of a NACK in phase 1) or when quorum is reached
      try {
        wait();
      } catch (InterruptedException _) {
      }
    }
    if (!this.done) {
      System.out.println("\n[GenericResponseCollector] Quorum of " + quorum + " reached with " + this.received + " responses");
      this.done = true;
    } else {
      System.out.println("\n[GenericResponseCollector] Done became true before reaching quorum of " + quorum + " with " + this.received + " responses");
    }
  }

  public synchronized void waitUntilDone() {
    while (!this.done) {
      try {
        wait();
      } catch (InterruptedException _) {
      }
    }
  }
}
