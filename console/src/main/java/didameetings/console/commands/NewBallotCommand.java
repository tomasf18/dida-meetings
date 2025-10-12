package didameetings.console.commands;

import didameetings.DidaMeetingsMaster.NewBallotReply;
import didameetings.DidaMeetingsMaster.NewBallotRequest;
import didameetings.DidaMeetingsMasterServiceGrpc.DidaMeetingsMasterServiceStub;
import didameetings.console.domain.ConsoleContext;
import didameetings.console.grpc.GrpcConsoleManager;
import didameetings.util.QuorumAwareCollectorStreamObserver;
import didameetings.util.Command;
import didameetings.util.QuorumAwareResponseCollector;

public class NewBallotCommand implements Command<ConsoleContext> {
  @Override
  public String id() {
    return "ballot";
  }

  @Override
  public void execute(ConsoleContext ctx, String[] args) {
    if (args.length < 3) {
      throw new IllegalArgumentException("Missing arguments!");
    }

    int ballot;
    int replica;

    try {
      ballot = Integer.parseInt(args[1]);

      if (ballot < ctx.getLastBallot()) {
        throw new IllegalArgumentException("Ballot must be larger or equal than " + ctx.getLastBallot() + ".\n");
      }
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException("Invalid ballot number!");
    }

    try {
      replica = Integer.parseInt(args[2]);
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException("Invalid replica number!");
    }

    GrpcConsoleManager service = ctx.getService();
    int requestId = ctx.getNextRequestId();
    ctx.setLastBallot(ballot);

    NewBallotRequest request = NewBallotRequest.newBuilder()
        .setReqId(requestId)
        .setNewBallot(ballot)
        .setCompletedBallot(ctx.getCompletedBallot())
        .build();

    QuorumAwareResponseCollector<NewBallotReply> collector = new QuorumAwareResponseCollector<>(1);
    QuorumAwareCollectorStreamObserver<NewBallotReply> observer = new QuorumAwareCollectorStreamObserver<>(collector, replica);

    service.call(replica, request, DidaMeetingsMasterServiceStub::newBallot, observer);

    new Thread(() -> {
      collector.waitUntilDone();

      NewBallotReply reply = collector.getCollectedResponses().getFirst();
      ctx.setCompletedBallot(reply.getCompletedBallot());
      System.out.println("New ballot " + ballot + " accepted by replica " + replica + ", completedBallot=" + reply.getCompletedBallot());
    }).start();
  }

  @Override
  public void printUsage() {
    System.out.println("Usage: ballot <ballotNumber> <replicaId>");
  }
}
