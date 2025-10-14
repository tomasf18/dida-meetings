package didameetings.server.grpc;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import didameetings.DidaMeetingsTopic.*;
import didameetings.DidaMeetingsTopicServiceGrpc;
import didameetings.server.state.ServerContext;
import io.grpc.stub.StreamObserver;
import didameetings.server.domain.FastTopicManager.TopicReplicationState;

public class GrpcTopicService extends DidaMeetingsTopicServiceGrpc.DidaMeetingsTopicServiceImplBase {
  private final ServerContext serverContext;

  public GrpcTopicService(ServerContext state) {
    this.serverContext = state;
  }

  @Override
  public void topicStateReplication(TopicStateReplicationRequest request, StreamObserver<TopicStateReplicationReply> responseObserver) {
    serverContext.getDebugMode().slowModeSleep();
    this.serverContext.getDebugMode().awaitUnfrozen();

    System.out.println("\n[GrpcTopicService topicStateReplication()] Entering topicStateReplication()");
    System.out.println("[GrpcTopicService topicStateReplication()] Received TopicStateReplicationRequest:");

    int serverId = request.getServerId();
    long version = request.getVersion();
    Map<Integer, Map<Integer, Integer>> neighborParticipantTopicsTable = new ConcurrentHashMap<>();

    System.out.println("  serverId=" + serverId);
    System.out.println("  version=" + version);
    System.out.println("  entries count=" + request.getEntriesCount());

    // create the table object
    for (MeetingParticipantTopicEntry entry : request.getEntriesList()) {
      int meetingId = entry.getMeetingId();
      int participantId = entry.getParticipantId();
      int topic = entry.getTopic();

      neighborParticipantTopicsTable.putIfAbsent(meetingId, new ConcurrentHashMap<>());
      neighborParticipantTopicsTable.get(meetingId).put(participantId, topic);

      System.out.println("   entry: meetingId=" + meetingId + ", participantId=" + participantId + ", topic=" + topic);
    }

    TopicReplicationState replicationState = new TopicReplicationState(version, neighborParticipantTopicsTable);

    this.serverContext.getFastTopicManager().mergeReceivedReplicationTopicState(replicationState);

    TopicStateReplicationReply response = TopicStateReplicationReply.newBuilder()
        .setServerId(serverContext.getReplicaId())
        .setAck(true)
        .build();
        
    responseObserver.onNext(response);
    responseObserver.onCompleted();
  }
}