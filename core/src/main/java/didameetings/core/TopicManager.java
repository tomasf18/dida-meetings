package didameetings.core;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class TopicManager {

  public record TopicKey(int meetingId, int participantId) {
  }

  public record TopicUpdate(int meetingId, int participantId, int topicId, long lamportClock,
                            int originReplicaId) {
  }

  private final Map<TopicKey, TopicUpdate> topics;

  public TopicManager() {
    this.topics = new ConcurrentHashMap<>();
  }

  public synchronized boolean applyUpdate(TopicUpdate topicUpdate) {
    TopicKey key = new TopicKey(topicUpdate.meetingId, topicUpdate.participantId);
    TopicUpdate current = topics.get(key);

    if (current == null || compare(topicUpdate, current) > 0) {
      this.topics.put(key, topicUpdate);
      return true;
    }
    return false;
  }

  private int compare(TopicUpdate a, TopicUpdate b) {
    if (a.lamportClock != b.lamportClock) {
      return Long.compare(a.lamportClock, b.lamportClock);
    }
    return Integer.compare(a.originReplicaId, b.originReplicaId);
  }
}
