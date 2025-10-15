package didameetings.server.grpc;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import didameetings.DidaMeetingsTopic.*;
import didameetings.DidaMeetingsTopicServiceGrpc;
import didameetings.server.state.ServerContext;
import io.grpc.stub.StreamObserver;
import didameetings.server.domain.DidaMeetingsCommand;
import static didameetings.server.domain.DidaMeetingsAction.*;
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

  @Override
  public void canExecuteTopicCommand(CanExecuteTopicCommandRequest request, StreamObserver<CanExecuteTopicCommandReply> responseObserver) {
    serverContext.getDebugMode().slowModeSleep();
    this.serverContext.getDebugMode().awaitUnfrozen();
    
    int meetingId = request.getMeetingId();
    int participantId = request.getParticipantId();

    System.out.println("\n[GrpcTopicService canExecuteTopicCommand()] Entering canExecuteTopicCommand()");
    System.out.println("[GrpcTopicService canExecuteTopicCommand()] Received CanExecuteTopicCommandRequest:");
    System.out.println("  meetingId=" + meetingId);
    System.out.println("  participantId=" + participantId);
    
    // need to check if I already have in request history the OPEN <meetingId> and ADD <meetingId> <participantId> commands
    DidaMeetingsCommand openCommand = new DidaMeetingsCommand(OPEN, meetingId); // might have not been executed yet, that's why I'm looking in request history and not in paxos log
    DidaMeetingsCommand addCommand = new DidaMeetingsCommand(ADD, meetingId, participantId);

    boolean addCommandAlreadyInHistory = this.serverContext.getReqHistory().checkIfRequestAlreadyInHistory(addCommand);
    boolean openCommandAlreadyInHistory = this.serverContext.getReqHistory().checkIfRequestAlreadyInHistory(openCommand);
    boolean canExecute = openCommandAlreadyInHistory && addCommandAlreadyInHistory;

    System.out.println("[GrpcTopicService canExecuteTopicCommand()] Sending '" + canExecute + "' in reply to the canExecuteTopicCommandRequest because:");
    System.out.println("  openCommandAlreadyInHistory=" + openCommandAlreadyInHistory + " for command <OPEN " + meetingId + ">");
    System.out.println("  addCommandAlreadyInHistory=" + addCommandAlreadyInHistory + " for command <ADD " + meetingId + " " + participantId + ">");

    CanExecuteTopicCommandReply reply = CanExecuteTopicCommandReply.newBuilder()
        .setServerId(serverContext.getReplicaId())
        .setCanExecute(canExecute)
        .build();

    responseObserver.onNext(reply);
    responseObserver.onCompleted();
  }
}