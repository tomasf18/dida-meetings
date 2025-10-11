package didameetings.server.domain;

import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.HashMap;

import didameetings.DidaMeetingsPaxos.*;
import didameetings.server.application.GrpcServerManagement;
import didameetings.server.state.ServerContext;
import didameetings.util.CollectorStreamObserver;
import didameetings.util.GenericResponseCollector;
import didameetings.util.MultiPaxosResponseProcessor;
import didameetings.util.PhaseTwoResponseProcessor;

public class PaxosCoordinator {

  public static class MultiPhaseOneResult {
    private final boolean success;
    private final Map<Integer, RequestRecord> phaseTwoAcceptedValues; // instanceNumber -> phaseTwoValue
    private final Map<Integer, RequestRecord> phaseTwoFreeToProposeValues; // instanceNumber -> phaseTwoValue
    private final int lastPaxosInstanceNumberFromAcceptors;

    public MultiPhaseOneResult(boolean success, Map<Integer, RequestRecord> phaseTwoAcceptedValues,
        Map<Integer, RequestRecord> phaseTwoFreeToProposeValues, int lastPaxosInstanceNumberFromAcceptors) {
      this.success = success;
      this.phaseTwoAcceptedValues = phaseTwoAcceptedValues;
      this.phaseTwoFreeToProposeValues = phaseTwoFreeToProposeValues;
      this.lastPaxosInstanceNumberFromAcceptors = lastPaxosInstanceNumberFromAcceptors;
    }

    public boolean isSuccess() {
      return success;
    }

    // sort by instanceNumber ascending
    public Map<Integer, RequestRecord> getPhaseTwoAcceptedValues() {
      return phaseTwoAcceptedValues.entrySet()
      .stream()
      .sorted(Map.Entry.comparingByKey())
      .collect(
      HashMap::new,
      (m, e) -> m.put(e.getKey(), e.getValue()),
      HashMap::putAll);
    }

    // sort by instanceNumber ascending
    public Map<Integer, RequestRecord> getPhaseTwoFreeToProposeValues() {
      return phaseTwoFreeToProposeValues.entrySet()
      .stream()
      .sorted(Map.Entry.comparingByKey())
      .collect(
      HashMap::new,
      (m, e) -> m.put(e.getKey(), e.getValue()),
      HashMap::putAll);
    }

    public int getLastPaxosInstanceNumberFromAcceptors() {
      return lastPaxosInstanceNumberFromAcceptors;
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

  public MultiPhaseOneResult runMultiPhaseOne(int currentBallot, int completedBallot, List<Integer> acceptors, int quorumSize) {

    System.out.println("\n[PaxosCoordinator runMultiPhaseOne()] Entering runMultiPhaseOne()");

    int numberOfAcceptors = acceptors.size();
    Map<Integer, RequestRecord> phaseTwoAcceptedValues = new HashMap<>();
    Map<Integer, RequestRecord> phaseTwoFreeToProposeValues = new HashMap<>();

    MultiPaxosRequest multiPaxosRequest = MultiPaxosRequest
        .newBuilder()
        .setRequestBallot(currentBallot)
        .setCompletedBallot(completedBallot)
        .build();

    System.out.println("[PaxosCoordinator runMultiPhaseOne()] Sending MultiPaxosRequest: currentBallot = " + currentBallot + ", completedBallot = " + completedBallot);

    MultiPaxosResponseProcessor multiPaxosResponseProcessor = new MultiPaxosResponseProcessor();
    GenericResponseCollector<MultiPaxosReply> multiPaxosCollector = new GenericResponseCollector<>(numberOfAcceptors, multiPaxosResponseProcessor);

    for (int i = 0; i < numberOfAcceptors; i++) {
      CollectorStreamObserver<MultiPaxosReply> multiPaxosObserver = new CollectorStreamObserver<>(multiPaxosCollector);
      communicator.getStub(acceptors.get(i)).multiPaxos(multiPaxosRequest, multiPaxosObserver);
    }

    multiPaxosCollector.waitForQuorum(quorumSize); // Make sure current quorum intersects with >= completedBallot quorum

    if (!multiPaxosResponseProcessor.getAccepted()) { // there is another leader with a higher ballot
      System.out.println("[PaxosCoordinator runMultiPhaseOne()] MultiPaxos Phase 1 not accepted, aborting ballot.");
      this.ballotAborted = true;
      int maxBallot = multiPaxosResponseProcessor.getMaxBallot();
      if (maxBallot > this.serverContext.getCurrentBallot()) {
        this.serverContext.setCurrentBallot(maxBallot);
      }
      return new MultiPhaseOneResult(false, new HashMap<>(), new HashMap<>(), -1); // ballot was aborted, return empty map (no phase two values)
    }
    
    // prepare each instance's phase two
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

    Map<Integer, MultiPaxosResponseProcessor.InstanceState> acceptedInstances = instancesState.entrySet().stream()
        .filter(entry -> entry.getValue().getValBallot() != -1) // filter instances where at least one acceptor had accepted a value
        .collect(
            HashMap::new,
            (m, e) -> m.put(e.getKey(), e.getValue()),
            HashMap::putAll);

    for (Map.Entry<Integer, MultiPaxosResponseProcessor.InstanceState> acceptedInstance : acceptedInstances.entrySet()) {
      int instanceNumber = acceptedInstance.getKey();
      int instanceLastWriteBallot = acceptedInstance.getValue().getValBallot(); // always <= currentBallot
      int instanceValue = acceptedInstance.getValue().getValue();
      System.out.println("[PaxosCoordinator runMultiPhaseOne()] Preparing Phase 2 for ALREADY ACCEPTED instance "
          + instanceNumber + ": lastWriteBallot=" + instanceLastWriteBallot + ", value=" + instanceValue);

      // to avoid re-proposing a request that was already received, check if I have it in my history, and if it's still pending and isn't already being processed
      RequestRecord requestRecord = this.serverContext.getReqHistory().getRequestRecord(instanceValue);
        
        // if I receive the paxos decision before the request
      while (requestRecord == null) { // TODO: Server might be stuck here forever if it is a new replica and leader, and the decided value is for a request it has never seen: might need to receive the full command details in the paxos Phase1
        System.out.println("[PaxosCoordinator runMultiPhaseOne()] Pending request record for commandId=" + instanceValue + " not available, waiting...");
        try {
          synchronized (this.serverContext.getReqHistory()) {
            this.serverContext.getReqHistory().wait();
          }
        } catch (InterruptedException _) {
          System.out.println("[PaxosCoordinator runMultiPhaseOne()] Interrupted while waiting for request record.");
        }
        requestRecord = this.serverContext.getReqHistory().getRequestRecord(instanceValue);
      }   
         
      if (requestRecord.isPending() && !requestRecord.isBeingProcessed()) { // must be pending and not being processed
        requestRecord.setBeingProcessed(true); // mark as being processed to avoid reuse
        phaseTwoAcceptedValues.put(instanceNumber, requestRecord);
      } else if (requestRecord.isBeingProcessed()) {
        System.out.println("[PaxosCoordinator runMultiPhaseOne()] Request record for commandId=" + instanceValue + " is already being processed, cannot re-propose.");
        // TODO: if it is already being processed, I don't have to do anything, right?
      } else {
        System.out.println("[PaxosCoordinator runMultiPhaseOne()] Request record for commandId=" + instanceValue + " is no longer pending, cannot re-propose.");
        // TODO: if it is not pending anymore, I also don't have to do anything here, right?
      }
    }

    Map<Integer, MultiPaxosResponseProcessor.InstanceState> freeToProposeInstances = instancesState.entrySet()
        .stream()
        .filter(entry -> entry.getValue().getValBallot() == -1) // filter instances where no acceptor had accepted a value
        .collect(
            HashMap::new,
            (m, e) -> m.put(e.getKey(), e.getValue()),
            HashMap::putAll);

    for (Map.Entry<Integer, MultiPaxosResponseProcessor.InstanceState> freeInstance : freeToProposeInstances.entrySet()) {
      int instanceNumber = freeInstance.getKey();
      System.out.println("[PaxosCoordinator runMultiPhaseOne()] Preparing Phase 2 for FREE TO PROPOSE instance " + instanceNumber);
      RequestRecord requestRecord = this.serverContext.getReqHistory().getFirstAvailablePending(); // I can propose any pending request 
      if (requestRecord != null) {
        requestRecord.setBeingProcessed(true);
        phaseTwoFreeToProposeValues.put(instanceNumber, requestRecord); // command ID (value) I want to propose
      } else {
        phaseTwoFreeToProposeValues.put(instanceNumber, this.serverContext.getReqHistory().getNoOpRequestRecord()); // no-op value when no pending request -> this way: majority answered with no accepted value, I can propose no-op for this instance
      }
    }

    return new MultiPhaseOneResult(true, phaseTwoAcceptedValues, phaseTwoFreeToProposeValues, multiPaxosResponseProcessor.getLastPaxosInstanceNumberFromAcceptors()); // success, return the phase two values
  }

  public Future<Boolean> runPhaseTwoAsync(int entryNumber, int ballot, int phaseTwoValue, List<Integer> acceptors, int quorumSize, ExecutorService paxosExecutor) {

    Callable<Boolean> task = () -> {

      System.out.println("\n[PaxosCoordinator runPhaseTwo()] Entering runPhaseTwo()");
      
      int numberOfAcceptors = acceptors.size();
      PhaseTwoRequest phaseTwoRequest = PhaseTwoRequest.newBuilder()
          .setInstance(entryNumber)
          .setRequestBallot(ballot)
          .setValue(phaseTwoValue)
          .build();

      PhaseTwoResponseProcessor phaseTwoProcessor = new PhaseTwoResponseProcessor(quorumSize);

      System.out.println("[PaxosCoordinator runPhaseTwo()] Sending PhaseTwoRequest: instance=" + entryNumber + ", ballot=" + ballot + ", value=" + phaseTwoValue);

      GenericResponseCollector<PhaseTwoReply> phaseTwoCollector = new GenericResponseCollector<>(numberOfAcceptors, phaseTwoProcessor);
      for (int i = 0; i < numberOfAcceptors; i++) {
        CollectorStreamObserver<PhaseTwoReply> phaseTwoObserver = new CollectorStreamObserver<>(phaseTwoCollector);
        communicator.getStub(acceptors.get(i)).phaseTwo(phaseTwoRequest, phaseTwoObserver);
      }

      System.out.println("[PaxosCoordinator runPhaseTwo()] Waiting for PhaseTwo responses...");
      // Wait for quorum of responses (this blocks inside the task)
      phaseTwoCollector.waitForQuorum(quorumSize);
      if (!phaseTwoProcessor.getAccepted()) {
        System.out.println("[PaxosCoordinator runPhaseTwo()] Phase 2 not accepted, aborting ballot.");
        this.ballotAborted = true;
        // update current ballot so leader loop learns about loss
        this.serverContext.setCurrentBallot(phaseTwoProcessor.getMaxballot());

        // Reset beingProcessed flag for the request that failed in Phase 2
        // Find the request that corresponds to this phaseTwoValue (command ID)
        RequestRecord failedRequest = this.serverContext.getReqHistory().getRequestRecord(phaseTwoValue);
        if (failedRequest != null) failedRequest.setBeingProcessed(false);
        return false;
      }
      // accepted succesfully
      System.out.println("[PaxosCoordinator runPhaseTwo] accepted instance=" + entryNumber);
      return true;
    };
    return paxosExecutor.submit(task);
  }
}
