package didameetings.app.commands;

import didameetings.DidaMeetingsMain.AddReply;
import didameetings.DidaMeetingsMain.AddRequest;
import didameetings.DidaMeetingsMainServiceGrpc.DidaMeetingsMainServiceStub;
import didameetings.app.domain.ClientContext;
import didameetings.app.domain.GrpcClientManager;
import didameetings.util.QuorumAwareCollectorStreamObserver;
import didameetings.util.Command;
import didameetings.util.QuorumAwareResponseCollector;

import java.util.ArrayList;

public class AddCommand implements Command<ClientContext> {
  @Override
  public String id() {
    return "add";
  }

  @Override
  public void execute(ClientContext ctx, String[] args) {
    if (args.length < 3) {
      throw new IllegalArgumentException("Missing arguments!");
    }

    int meetingId;
    int participantId;

    try {
      meetingId = Integer.parseInt(args[1]);
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException("Invalid meeting id!");
    }

    try {
      participantId = Integer.parseInt(args[2]);
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException("Invalid participant id!");
    }

    GrpcClientManager service = ctx.getService();
    int requestId = ctx.getNextRequestId();
    int nServers = ctx.getNumberOfServers();

    AddRequest request = AddRequest.newBuilder()
        .setReqId(requestId)
        .setMeetingId(meetingId)
        .setParticipantId(participantId)
        .build();

    QuorumAwareResponseCollector<AddReply> collector = new QuorumAwareResponseCollector<>(nServers);

    for (int i = 0; i < nServers; i++) {
      int serverId = i;
      service.call(serverId, request, DidaMeetingsMainServiceStub::add, new QuorumAwareCollectorStreamObserver<>(collector, serverId));
    }

    collector.waitForNumResponses(ctx.getAppConfig().getResponsesNeeded());
    ArrayList<AddReply> replies = collector.getCollectedResponses();
    if (replies.size() >= ctx.getAppConfig().getResponsesNeeded() && replies.get(0).getResult()) {
      System.out.println("Added Participant " + participantId + " to meeting with id " + meetingId + ".");
    } else {
      System.out.println("Failed to add participant " + participantId + " to meeting with id " + meetingId + ".");
    }
  }

  public void printUsage() {
    System.out.println("Usage: add <meetingId> <participantId>");
  }
}