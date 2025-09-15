package didameetings.server.domain.paxos;

public class PaxosInstance {
  int instance_nb;
  int command_id;
  int read_ballot;
  int write_ballot;
  int accept_ballot;
  int n_accepts;
  boolean decided;
  boolean value_is_locked;

  public PaxosInstance() {
    this.instance_nb = 0;
    this.command_id = 0;
    this.read_ballot = -1;
    this.write_ballot = -1;
    this.accept_ballot = -1;
    this.n_accepts = 0;
    this.decided = false;
    this.value_is_locked = false;
  }

  public PaxosInstance(int id) {
    this.instance_nb = id;
    this.command_id = 0;
    this.read_ballot = -1;
    this.write_ballot = -1;
    this.accept_ballot = -1;
    this.n_accepts = 0;
    this.decided = false;
    this.value_is_locked = false;
  }

  public PaxosInstance(int id, int ballot) {
    this.instance_nb = id;
    this.command_id = 0;
    this.read_ballot = ballot;
    this.write_ballot = -1;
    this.accept_ballot = -1;
    this.n_accepts = 0;
    this.decided = false;
    this.value_is_locked = false;
  }

  // Getters and setters
  
  public boolean isDecided() {
    return this.decided;
  }

  public int getAcceptBallot() {
    return this.accept_ballot;
  }

  public int getCommandId() {
    return this.command_id;
  }

  public int getWriteBallot() {
    return this.write_ballot;
  }

  public int getAccepts() {
    return this.n_accepts;
  }

  public void setReadBallot(int newRBallot) {
    this.read_ballot = newRBallot;
  }

  public void setCommandId(int newCommand) {
    this.command_id = newCommand;
  }

  public void setWriteBallot(int newWBallot) {
    this.write_ballot = newWBallot;
  }

  public void increaseAccepts() {
    this.n_accepts++;
  }

  public void setDecided(boolean val) {
    this.decided = val;
  }

  public void setAcceptBallot(int newABallot) {
    this.accept_ballot = newABallot;
  }

  public void setNAccepts(int n) {
    this.n_accepts = n;
  }
}
