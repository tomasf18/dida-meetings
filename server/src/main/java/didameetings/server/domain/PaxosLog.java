package didameetings.server.domain;

import java.util.ArrayList;
import java.util.Hashtable;
import java.util.List;

public class PaxosLog {
  private Hashtable<Integer, PaxosInstance> log;

  public PaxosLog() {
    this.log = new Hashtable<Integer, PaxosInstance>();
  }

  public synchronized int length() {
    return this.log.size();
  }

  public synchronized PaxosInstance getEntry(int position) {
    return this.log.get(position);
  }

  public synchronized int getLastInstanceNumber() {
    if (this.log.isEmpty()) {
      return -1;
    } else {
      return this.log.size() - 1;
    }
  }

  public synchronized PaxosInstance testAndSetEntry(int position) {
    PaxosInstance entry = this.log.get(position);

    if (entry == null) {
      entry = new PaxosInstance(position);
      this.log.put(position, entry);
    }
    return entry;
  }

  public synchronized PaxosInstance testAndSetEntry(int position, int ballot) {
    PaxosInstance entry = this.log.get(position);

    if (entry == null) {
      entry = new PaxosInstance(position, ballot);
      this.log.put(position, entry);
    }
    return entry;
  }

  public synchronized List<Integer> getUndecidedInstances() {
    List<Integer> undecidedInstances = new ArrayList<>();
    for (int i = 0; i < this.log.size(); i++) {
      PaxosInstance entry = this.log.get(i);
      if (entry == null || !entry.isDecided()) {
        undecidedInstances.add(i);
      }
    }
    return undecidedInstances;
  }

  public int getDecidedInstancesWithValuePriorToInstance(int instanceId, int value) {
    int count = 0;
    for (int i = 0; i <= instanceId; i++) {
      PaxosInstance entry = this.log.get(i);
      if (entry != null && entry.isDecided() && entry.getCommandId() == value) {
        count++;
      }
    }
    return count;
  }

  public synchronized List<Integer> getInstancesSinceCompletedBallot(int completedBallot) {
    List<Integer> instances = new ArrayList<>();
    for (int i = 0; i < this.log.size(); i++) {
      PaxosInstance entry = this.log.get(i);
      if (entry != null && (entry.getAcceptBallot() >= completedBallot || (entry.getWriteBallot() == -1 && entry.getReadBallot() >= completedBallot))) {
        instances.add(i);
      }
    }
    return instances;
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append(String.format("%-10s | %-30s\n", "Position", "Entry"));
    sb.append("-----------------------------------------------\n");
    for (int i = 0; i < this.log.size(); i++) {
      PaxosInstance entry = this.log.get(i);
      String entryStr = (entry != null) ? entry.toString() : "null";
      sb.append(String.format("%-10d | %-30s\n", i, entryStr));
    }
    return sb.toString();
  }
}
