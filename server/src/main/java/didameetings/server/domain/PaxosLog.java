package didameetings.server.domain;

import java.util.Hashtable;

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
