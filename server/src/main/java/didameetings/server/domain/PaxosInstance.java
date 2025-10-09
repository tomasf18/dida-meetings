package didameetings.server.domain;

public class PaxosInstance {
  int instanceNumber;
  int commandId;
  int readBallot;
  int writeBallot;
  int acceptBallot;
  int numberOfAccepts;
  boolean decided;
  boolean valueIsLocked;

  public PaxosInstance() {
    this.instanceNumber = 0;
    this.commandId = 0;
    this.readBallot = 0; // read ballot starts at 0 because leader 0 reads all for multi-paxos
    this.writeBallot = -1;
    this.acceptBallot = -1;
    this.numberOfAccepts = 0;
    this.decided = false;
    this.valueIsLocked = false;
  }

  public PaxosInstance(int instanceNumber) {
    this.instanceNumber = instanceNumber;
    this.commandId = 0;
    this.readBallot = 0; // read ballot starts at 0 because leader 0 reads all for multi-paxos
    this.writeBallot = -1;
    this.acceptBallot = -1;
    this.numberOfAccepts = 0;
    this.decided = false;
    this.valueIsLocked = false;
  }

  public PaxosInstance(int instanceNumber, int ballot) {
    this.instanceNumber = instanceNumber;
    this.commandId = 0;
    this.readBallot = ballot;
    this.writeBallot = -1;
    this.acceptBallot = -1;
    this.numberOfAccepts = 0;
    this.decided = false;
    this.valueIsLocked = false;
  }

  // Getters and setters
  public int getInstanceNumber() {return instanceNumber;}

  public synchronized boolean isDecided() {
    return this.decided;
  }

  public synchronized int getAcceptBallot() {
    return this.acceptBallot;
  }

  public int getCommandId() {
    return this.commandId;
  }

  public int getReadBallot() {
    return this.readBallot;
  }

  public int getWriteBallot() {
    return this.writeBallot;
  }

  public synchronized int getAccepts() {
    return this.numberOfAccepts;
  }

  public void setReadBallot(int newRBallot) {
    this.readBallot = newRBallot;
  }

  public void setCommandId(int newCommand) {
    this.commandId = newCommand;
  }

  public void setWriteBallot(int newWBallot) {
    this.writeBallot = newWBallot;
  }

  public synchronized void increaseAccepts() {
    this.numberOfAccepts++;
  }

  public synchronized void setDecided(boolean val) {
    this.decided = val;
    this.notifyAll();
  }

  public void setAcceptBallot(int newABallot) {
    this.acceptBallot = newABallot;
  }

  public void setNumberOfAccepts(int n) {
    this.numberOfAccepts = n;
  }

  public String toString() {
    return String.format("Instance %d: {cmdId=%d, rBallot=%d, wBallot=%d}",
        this.instanceNumber, this.commandId, this.readBallot, this.writeBallot);
  }
}
