package didameetings.server.grpc;

import didameetings.TopicReplication.*;
import didameetings.TopicReplicationServiceGrpc;
import didameetings.core.TopicManager;
import didameetings.server.application.CommandExecutor;
import didameetings.server.domain.DidaMeetingsAction;
import didameetings.server.domain.DidaMeetingsCommand;
import didameetings.server.state.ServerContext;
import io.grpc.stub.StreamObserver;

public class GrpcTopicReplicationService extends TopicReplicationServiceGrpc.TopicReplicationServiceImplBase {

  ServerContext serverContext;
  CommandExecutor commandExecutor;

  public GrpcTopicReplicationService(ServerContext serverContext) {
    this.serverContext = serverContext;
    this.commandExecutor = new CommandExecutor(this.serverContext.getMeetingManager());
  }

  @Override
  public void propagate(UpdateRequest request, StreamObserver<UpdateReply> responseObserver) {

    int meetingId = request.getMeetingId();
    int participantId = request.getParticipantId();
    int topicId = request.getTopicId();
    long clock = request.getLamportClock();
    int replicaId = request.getOriginReplicaId();

    System.out.println("[GrpcTopicReplicationService] Received topic replication request, " +
        "meetingId = " + meetingId + ", participantId = " + participantId + ", topicId = " + topicId + ", clock = " + clock + ", replicaId = " + replicaId);

    TopicManager.TopicUpdate update = new TopicManager.TopicUpdate(meetingId, participantId,
        topicId, clock, replicaId);

    boolean applied = this.serverContext.getTopicManager().applyUpdate(update);
    if (applied) {
      this.commandExecutor.execute(new DidaMeetingsCommand(DidaMeetingsAction.TOPIC, meetingId,
          participantId, topicId));
    }

    UpdateReply response = UpdateReply.newBuilder().setAck(true).build();
    System.out.println("[GrpcTopicReplicationService] Sending ACK reply to replicaId: " + replicaId);

    responseObserver.onNext(response);
    responseObserver.onCompleted();
  }
}
