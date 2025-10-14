package didameetings.server.domain;

public class RequestRecord {
  private int requestId;
  private DidaMeetingsCommand request;
  private boolean responseAvailable;
  private boolean responseValue;
  private boolean pending;
  private boolean beingProcessed;

  public RequestRecord(int id) {
    this.requestId = id;
    this.request = null;
    this.responseAvailable = false;
    this.responseValue = false;
    this.pending = true;
    this.beingProcessed = false;
  }

  public RequestRecord(int id, DidaMeetingsCommand requestCommand) {
    this.requestId = id;
    this.request = requestCommand;
    this.responseAvailable = false;
    this.responseValue = false;
    this.pending = true;
    this.beingProcessed = false;
  }

  // Getter and Setter methods for all fields
  public DidaMeetingsCommand getRequest() {
    return this.request;
  }

  public void setRequest(DidaMeetingsCommand requestCommand) {
    this.request = requestCommand;
  }

  public int getId() {
    return this.requestId;
  }

  public boolean getResponseValue() {
    return this.responseValue;
  }

  public boolean isPending() {
    return this.pending;
  }

  public void setPendingStatus(boolean pending) {
    this.pending = pending;
  }

  public boolean isBeingProcessed() {
    return this.beingProcessed;
  }

  public boolean isProcessedButNotExecuted() {
    return !this.pending && !this.beingProcessed;
  }

  public boolean isExecuted() {
    return this.responseAvailable;
  }

  public void setBeingProcessed(boolean beingProcessed) {
    this.beingProcessed = beingProcessed;
  }

  public synchronized void setResponse(boolean resp) {
    this.responseValue = resp;
    this.responseAvailable = true;
    this.notifyAll();
  }

  public synchronized boolean waitForResponse() {
    while (!this.responseAvailable) {
      try {
        wait();
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        // decide policy: return false on interrupt to unblock waiting client.
        return false;
      }
    }
    return this.responseValue;
  }
}
