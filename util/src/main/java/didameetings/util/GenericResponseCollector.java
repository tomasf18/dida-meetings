package didameetings.util;

import java.util.ArrayList;

public class GenericResponseCollector<T> {
  private final GenericResponseProcessor<T> processor;
  private final ArrayList<T> collected_responses = new ArrayList<>();
  private int received;
  private int pending;
  private boolean done;

  public GenericResponseCollector(int maxresponses) {
    this.processor = null;
    this.received = 0;
    this.pending = maxresponses;
    this.done = false;
  }

  public GenericResponseCollector(int maxresponses, GenericResponseProcessor<T> p) {
    this.processor = p;
    this.received = 0;
    this.pending = maxresponses;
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
      notifyAll();
    }
  }

  public synchronized void addNoResponse() {
    this.pending--;
    if (this.pending == 0) {
      this.done = true;
      notifyAll();
    }
  }

  public synchronized void waitForQuorum(int quorum) {
    while ((!this.done) && (this.received < quorum)) {
      try {
        wait();
      } catch (InterruptedException _) {
      }
    }
    this.done = true; // ???? if the condition is met, then the done variable is set to true, so why is this line here? 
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
