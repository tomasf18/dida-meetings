package didameetings.app.commands;

import didameetings.DidaMeetingsMain.AddReply;
import didameetings.DidaMeetingsMain.AddRequest;
import didameetings.DidaMeetingsMainServiceGrpc.DidaMeetingsMainServiceStub;
import didameetings.app.domain.ClientContext;
import didameetings.app.domain.GrpcClientManager;
import didameetings.util.CollectorStreamObserver;
import didameetings.util.Command;
import didameetings.util.GenericResponseCollector;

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

    GenericResponseCollector<AddReply> collector = new GenericResponseCollector<>(nServers);

    for (int i = 0; i < nServers; i++) {
      service.call(i, request, DidaMeetingsMainServiceStub::add, new CollectorStreamObserver<>(collector));
    }

    // collector.waitUntilDone(); ??? 
    collector.waitForQuorum(ctx.getAppConfig().getResponsesNeeded());
    ArrayList<AddReply> replies = collector.getCollectedResponses();
    // if (replies.size() >= nServers && replies.getFirst().getResult()) {
    //   System.out.println("Added Participant " + participantId + " to meeting with id " + meetingId + ".");
    // } else {
    //   System.out.println("Failed to add participant " + participantId + " to meeting with id " + meetingId + ".");
    // }
    if (replies.size() >= ctx.getAppConfig().getResponsesNeeded() && replies.getFirst().getResult()) {
      System.out.println("Added Participant " + participantId + " to meeting with id " + meetingId + ".");
    } else {
      System.out.println("Failed to add participant " + participantId + " to meeting with id " + meetingId + ".");
    }
  }

  public void printUsage() {
    System.out.println("Usage: add <meetingId> <participantId>");
  }
}