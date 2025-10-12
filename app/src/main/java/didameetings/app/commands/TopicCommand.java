package didameetings.app.commands;

import didameetings.DidaMeetingsMain.TopicReply;
import didameetings.DidaMeetingsMain.TopicRequest;
import didameetings.DidaMeetingsMainServiceGrpc.DidaMeetingsMainServiceStub;
import didameetings.app.domain.ClientContext;
import didameetings.app.domain.GrpcClientManager;
import didameetings.util.QuorumAwareCollectorStreamObserver;
import didameetings.util.Command;
import didameetings.util.QuorumAwareResponseCollector;

import java.util.ArrayList;

public class TopicCommand implements Command<ClientContext> {
  @Override
  public String id() {
    return "topic";
  }

  @Override
  public void execute(ClientContext ctx, String[] args) {
    if (args.length < 4) {
      throw new IllegalArgumentException("Missing arguments");
    }


    int meetingId;
    int participantId;
    int topicId;

    try {
      meetingId = Integer.parseInt(args[1]);
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException("Invalid meeting id");
    }

    try {
      participantId = Integer.parseInt(args[2]);
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException("Invalid participant id");
    }

    try {
      topicId = Integer.parseInt(args[3]);
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException("Invalid topic id");
    }

    GrpcClientManager service = ctx.getService();
    int requestId = ctx.getNextRequestId();
    int nServers = ctx.getNumberOfServers();

    TopicRequest request = TopicRequest.newBuilder()
        .setReqId(requestId)
        .setMeetingId(meetingId)
        .setParticipantId(participantId)
        .setTopicId(topicId)
        .build();

    QuorumAwareResponseCollector<TopicReply> collector = new QuorumAwareResponseCollector<>(nServers);

    for (int i = 0; i < nServers; i++) {
      int serverId = i;
      service.call(serverId, request, DidaMeetingsMainServiceStub::topic, new QuorumAwareCollectorStreamObserver<>(collector, serverId));
    }

    collector.waitForNumResponses(ctx.getAppConfig().getResponsesNeeded());
    ArrayList<TopicReply> responses = collector.getCollectedResponses();
    if (responses.size() >= ctx.getAppConfig().getResponsesNeeded() && responses.get(0).getResult()) {
      System.out.println(
          "Added topic " + topicId + " to participant " + participantId + " for meeting " + meetingId);
    } else {
      System.out.println(
          "Failed to add topic " + topicId + " to participant " + participantId + " for meeting " + meetingId);
    }
  }

  public void printUsage() {
    System.out.println("Usage: topic <meetingId> <participantId> <topicId>");
  }
}