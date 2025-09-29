package didameetings.server.domain;

import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import java.util.HashMap;

import didameetings.DidaMeetingsPaxos.*;
import didameetings.server.application.GrpcServerManagement;
import didameetings.server.state.ServerContext;
import didameetings.util.CollectorStreamObserver;
import didameetings.util.GenericResponseCollector;
import didameetings.util.MultiPaxosResponseProcessor;
import didameetings.util.PhaseOneResponseProcessor;
import didameetings.util.PhaseTwoResponseProcessor;

public class PaxosCoordinator {

  public static class MultiPhaseOneResult {
    private final boolean success;
    private final Map<Integer, RequestRecord> phaseTwoValues; // instanceNumber -> phaseTwoValue

    public MultiPhaseOneResult(boolean success, Map<Integer, RequestRecord> phaseTwoValues) {
      this.success = success;
      this.phaseTwoValues = phaseTwoValues;
    }

    public boolean isSuccess() {
      return success;
    }

    // sort by instanceNumber ascending
    public Map<Integer, RequestRecord> getPhaseTwoValues() {
      return phaseTwoValues.entrySet()
          .stream()
          .sorted(Map.Entry.comparingByKey())
          .collect(
              HashMap::new,
              (m, e) -> m.put(e.getKey(), e.getValue()),
              HashMap::putAll);
    }
  }

  private final ServerContext serverContext;
  private final GrpcServerManagement communicator;
  private boolean ballotAborted;

  public PaxosCoordinator(ServerContext serverContext, GrpcServerManagement comm) {
    this.serverContext = serverContext;
    this.communicator = comm;
    this.ballotAborted = false;
  }

  public MultiPhaseOneResult runMultiPhaseOne(int currentBallot, List<Integer> acceptors, int numberOfAcceptors,
      int quorumSize) {

    System.out.println("\n[PaxosCoordinator runMultiPhaseOne()] Entering runMultiPhaseOne()");

    Map<Integer, RequestRecord> phaseTwoValues = new HashMap<>(); // instanceNumber -> phaseTwoValue (command)

    MultiPaxosRequest multiPaxosRequest = MultiPaxosRequest
        .newBuilder()
        .setRequestBallot(currentBallot)
        .build();

    System.out.println("[PaxosCoordinator runMultiPhaseOne()] Sending MultiPaxosRequest: ballot = " + currentBallot);

    MultiPaxosResponseProcessor multiPaxosResponseProcessor = new MultiPaxosResponseProcessor();
    GenericResponseCollector<MultiPaxosReply> multiPaxosCollector = new GenericResponseCollector<>(numberOfAcceptors,
        multiPaxosResponseProcessor);

    for (int i = 0; i < numberOfAcceptors; i++) {
      CollectorStreamObserver<MultiPaxosReply> multiPaxosObserver = new CollectorStreamObserver<>(multiPaxosCollector);
      communicator.getStub(acceptors.get(i)).multiPaxos(multiPaxosRequest, multiPaxosObserver);
    }

    multiPaxosCollector.waitForQuorum(this.serverContext.getSchedule().quorumSize(currentBallot));

    if (!multiPaxosResponseProcessor.getAccepted()) { // there is another leader with a higher ballot
      System.out.println("[PaxosCoordinator runMultiPhaseOne()] MultiPaxos Phase 1 not accepted, aborting ballot.");
      this.ballotAborted = true;
      int maxBallot = multiPaxosResponseProcessor.getMaxBallot();
      if (maxBallot > this.serverContext.getCurrentBallot()) {
        this.serverContext.setCurrentBallot(maxBallot);
      }
      return new MultiPhaseOneResult(false, new HashMap<>()); // ballot was aborted, return empty map (no phase two
                                                              // values)
    } else { // prepare each instance's phase two
      int lastPaxosInstanceNumberFromAcceptors = multiPaxosResponseProcessor.getLastPaxosInstanceNumberFromAcceptors();
      if (lastPaxosInstanceNumberFromAcceptors != -1) { // -1 means no instance reported by any acceptor, so I stick to what I had
        this.serverContext.setEntryNumber(lastPaxosInstanceNumberFromAcceptors + 1);
      } else {
        this.serverContext.setEntryNumber(this.serverContext.getPaxosLog().getLastInstanceNumber() + 1);
      }

      System.out.println("[PaxosCoordinator runMultiPhaseOne()] MultiPaxos Phase 1 accepted, preparing Phase 2. Setting next Paxos entry to: " + this.serverContext.getEntryNumber());
      
      Map<Integer, MultiPaxosResponseProcessor.InstanceState> instancesState = multiPaxosResponseProcessor.getInstances();
      if (instancesState.isEmpty()) {
        System.out.println("[PaxosCoordinator runMultiPhaseOne()] No instances reported by acceptors. No Phase 2 requests to send.");
      }

      for (Map.Entry<Integer, MultiPaxosResponseProcessor.InstanceState> instance : instancesState.entrySet()) {
        int instanceNumber = instance.getKey();
        int instanceLastWriteBallot = instance.getValue().getValBallot(); // always <= currentBallot
        int instanceValue = instance.getValue().getValue();
        System.out.println("[PaxosCoordinator runMultiPhaseOne()] Preparing Phase 2 for instance " + instanceNumber + ": lastWriteBallot=" + instanceLastWriteBallot + ", value=" + instanceValue);
        
        if (instanceLastWriteBallot > -1) { // at least one acceptor had already accepted a value for this instance
          // to avoid re-proposing a request that was already received, check if I have it in my history, and if it's still pending and isn't already being processed
          RequestRecord requestRecord = this.serverContext.getReqHistory().getRequestRecord(instanceValue);
          // if I receive the paxos decision before the request 
          while (requestRecord == null) { // TODO: Server might be stuck here forever if it is a new replica and leader, and the decided value is for a request it has never seen: might need to receive the full command details in the paxos Phase1
            System.out.println("[PaxosCoordinator runMultiPhaseOne()] Pending request record for commandId=" + instanceValue + " not available, waiting...");
            try {
              wait();
            } catch (InterruptedException _) {
              System.out.println("[PaxosCoordinator runMultiPhaseOne()] Interrupted while waiting for request record.");
            }
            requestRecord = this.serverContext.getReqHistory().getRequestRecord(instanceValue);
          }

          if (requestRecord.isPending() && !requestRecord.isBeingProcessed()) { // must be pending and not being processed
            requestRecord.setBeingProcessed(true); // mark as being processed to avoid reuse
            phaseTwoValues.put(instanceNumber, requestRecord);
          } else if (requestRecord.isBeingProcessed()) {
            System.out.println("[PaxosCoordinator runMultiPhaseOne()] Request record for commandId=" + instanceValue + " is already being processed, cannot re-propose.");
            // TODO: if it is already being processed, I don't have to do anything, right?
          } else {
            System.out.println("[PaxosCoordinator runMultiPhaseOne()] Request record for commandId=" + instanceValue + " is no longer pending, cannot re-propose.");
            // TODO: if it is not pending anymore, I also don't have to do anything here, right?
          }
        } else {
          RequestRecord requestRecord = this.serverContext.getReqHistory().getFirstAvailablePending(); // I can propose any pending request
          if (requestRecord != null) {
            requestRecord.setBeingProcessed(true);
            phaseTwoValues.put(instanceNumber, requestRecord); // command ID (value) I want to propose
          } else {
            phaseTwoValues.put(instanceNumber, new RequestRecord(-1)); // no-op value when no pending request -> this way: majority answered with no accepted value, I can propose no-op for this instance
          }
        }
      }
      return new MultiPhaseOneResult(true, phaseTwoValues); // success, return the phase two values
    }
  }

  public boolean runPhaseTwo(int entryNumber, int ballot, int phaseTwoValue, List<Integer> acceptors,
      int numberOfAcceptors, int quorumSize) {

    PhaseTwoRequest phaseTwoRequest = PhaseTwoRequest.newBuilder()
        .setInstance(entryNumber)
        .setRequestBallot(ballot)
        .setValue(phaseTwoValue)
        .build();

    PhaseTwoResponseProcessor phaseTwoProcessor = new PhaseTwoResponseProcessor(quorumSize);

    System.out.println("\n[PaxosCoordinator runPhaseTwo()] Entering runPhaseTwo()");
    System.out.println("[PaxosCoordinator runPhaseTwo()] Sending PhaseTwoRequest: instance=" + entryNumber + ", ballot=" + ballot
        + ", value=" + phaseTwoValue);

    GenericResponseCollector<PhaseTwoReply> phaseTwoCollector = new GenericResponseCollector<>(numberOfAcceptors,
        phaseTwoProcessor);
    for (int i = 0; i < numberOfAcceptors; i++) {
      CollectorStreamObserver<PhaseTwoReply> phaseTwoObserver = new CollectorStreamObserver<>(phaseTwoCollector);
      communicator.getStub(acceptors.get(i)).phaseTwo(phaseTwoRequest, phaseTwoObserver);
    }

    System.out.println("[PaxosCoordinator runPhaseTwo()] Waiting for PhaseTwo responses...");
    phaseTwoCollector.waitForQuorum(serverContext.getSchedule().quorumSize(ballot));
    if (!phaseTwoProcessor.getAccepted()) {
      System.out.println("[PaxosCoordinator runPhaseTwo()] Phase 2 not accepted, aborting ballot.");
      this.ballotAborted = true;
      this.serverContext.setCurrentBallot(phaseTwoProcessor.getMaxballot());

      // Reset beingProcessed flag for the request that failed in Phase 2
      // Find the request that corresponds to this phaseTwoValue (command ID)
      RequestRecord failedRequest = this.serverContext.getReqHistory().getRequestRecord(phaseTwoValue);
      if (failedRequest != null) {
        failedRequest.setBeingProcessed(false);
      }
    }
    System.out.println("[PaxosCoordinator runPhaseTwo()] Phase 2 ended: ballotAborted=" + this.ballotAborted);
    return !this.ballotAborted;
  }
}
