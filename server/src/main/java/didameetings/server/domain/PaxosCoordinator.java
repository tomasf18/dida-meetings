package didameetings.server.domain;

import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.ArrayList;
import java.util.HashMap;

import didameetings.DidaMeetingsPaxos.*;
import didameetings.server.application.GrpcServerManagement;
import didameetings.server.state.ServerContext;
import didameetings.util.QuorumAwareCollectorStreamObserver;
import didameetings.util.QuorumAwareResponseCollector;
import didameetings.util.MultiPaxosResponseProcessor;
import didameetings.util.PhaseTwoResponseProcessor;
import didameetings.util.QuorumConfiguration;
import java.util.Set;
import java.util.HashSet;
import java.util.LinkedHashSet;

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

  public PaxosCoordinator(ServerContext serverContext) {
    this.serverContext = serverContext;
    this.communicator = serverContext.getCommunicator();
    this.ballotAborted = false;
  }

  public MultiPhaseOneResult runMultiPhaseOne(int currentBallot, int completedBallot, List<Integer> acceptors) {

    System.out.println("\n[PaxosCoordinator runMultiPhaseOne()] Entering runMultiPhaseOne with acceptors: " + acceptors + " between ballots " + completedBallot + " and " + currentBallot);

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
    QuorumAwareResponseCollector<MultiPaxosReply> multiPaxosCollector = new QuorumAwareResponseCollector<>(numberOfAcceptors, multiPaxosResponseProcessor);
    
    // send requests to all acceptors
    for (int i = 0; i < numberOfAcceptors; i++) {
      int acceptorId = acceptors.get(i);
      QuorumAwareCollectorStreamObserver<MultiPaxosReply> multiPaxosObserver = new QuorumAwareCollectorStreamObserver<>(multiPaxosCollector, acceptorId);
      communicator.getPaxosStub(acceptorId).multiPaxos(multiPaxosRequest, multiPaxosObserver);
    }
    
    // wait for ballot quorums in descending order starting from previous ballot
    if (!waitForBallotQuorums(currentBallot, multiPaxosCollector, multiPaxosResponseProcessor)) {
      return new MultiPhaseOneResult(false, new HashMap<>(), new HashMap<>(), -1);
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
      return new MultiPhaseOneResult(true, new HashMap<>(), new HashMap<>(), lastPaxosInstanceNumberFromAcceptors); // success, but no phase two values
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
      while (requestRecord == null) { // server might be stuck here forever if it is a new replica and leader, and the decided value is for a request it has never seen: might need to receive the full command details in the paxos Phase1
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
        // if it is already being processed, I don't have to do anything, right?
      } else {
        System.out.println("[PaxosCoordinator runMultiPhaseOne()] Request record for commandId=" + instanceValue + " is no longer pending, cannot re-propose.");
        // if it is not pending anymore, I also don't have to do anything here, right?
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

  private boolean waitForBallotQuorums(int currentBallot, QuorumAwareResponseCollector<MultiPaxosReply> multiPaxosCollector,
                                              MultiPaxosResponseProcessor multiPaxosResponseProcessor) {
    Set<Integer> alreadyAwaitedBallotQuorums = new HashSet<>();
    List<Integer> ballotsToAwait = new ArrayList<>(); // priority list to maintain descending order
    LinkedHashSet<Integer> newBallotsFromReceivedInstances = null;

    int previousBallot = currentBallot - 1;
    ballotsToAwait.add(previousBallot);

    System.out.println("[PaxosCoordinator waitForBallotQuorums()] Starting with ballot: " + previousBallot);

    while (!ballotsToAwait.isEmpty()) {
      // to always process highest ballot first
      ballotsToAwait.sort((a, b) -> Integer.compare(b, a)); // descending order
      
      int ballot = ballotsToAwait.remove(0); // take the highest ballot
      
      if (ballot >= 0 && !alreadyAwaitedBallotQuorums.contains(ballot)) {
        System.out.println("[PaxosCoordinator waitForBallotQuorums()] Waiting for ballot: " + ballot);
        
        if (!waitForSingleBallotQuorum(ballot, multiPaxosCollector, multiPaxosResponseProcessor, alreadyAwaitedBallotQuorums)) {
          return false; // failed to get quorum for this ballot
        }

        // after successfully waiting for a ballot quorum, refresh the list of ballots from instances
        newBallotsFromReceivedInstances = multiPaxosResponseProcessor.getBallotsFromReceivedInstances();
        for (Integer newBallot : newBallotsFromReceivedInstances) {
          if (newBallot >= 0 && !alreadyAwaitedBallotQuorums.contains(newBallot) && !ballotsToAwait.contains(newBallot)) {
            ballotsToAwait.add(newBallot);
            System.out.println("[PaxosCoordinator waitForBallotQuorums()] Added newly discovered ballot: " + newBallot);
          }
        }
      }
    }

    System.out.println("[PaxosCoordinator waitForBallotQuorums()] All ballots successfully awaited: " + alreadyAwaitedBallotQuorums);
    return true; // all ballots successfully awaited
  }
  
  private boolean waitForSingleBallotQuorum(int ballot, QuorumAwareResponseCollector<MultiPaxosReply> multiPaxosCollector,
                                                MultiPaxosResponseProcessor multiPaxosResponseProcessor, Set<Integer> alreadyAwaitedBallotQuorums) {

    // configure the quorum for this ballot
    Set<Integer> ballotAcceptors = new HashSet<>(serverContext.getSchedule().acceptors(ballot));
    QuorumConfiguration ballotQuorum = new QuorumConfiguration(ballot, ballotAcceptors);
    multiPaxosCollector.addQuorumConfiguration(ballot, ballotQuorum);
    
    // wait for intersection with this ballot's quorum (might be already satisfied)
    System.out.println("[PaxosCoordinator waitForSingleBallotQuorum()] Waiting for quorum intersection with acceptors of ballot " + ballot + "...");
    multiPaxosCollector.waitForBallotQuorum(ballot);
    alreadyAwaitedBallotQuorums.add(ballot);
    
    // check if the response was accepted
    if (!multiPaxosResponseProcessor.getAccepted()) {
      System.out.println("[PaxosCoordinator waitForSingleBallotQuorum()] MultiPaxos Phase 1 not accepted for ballot " + ballot + ", aborting.");
      this.ballotAborted = true;
      int maxBallot = multiPaxosResponseProcessor.getMaxBallot();
      if (maxBallot > this.serverContext.getCurrentBallot()) {
        this.serverContext.setCurrentBallot(maxBallot);
      }
      return false;
    }
    
    return true;
  }


  public Future<Boolean> runPhaseTwoAsync(int entryNumber, int ballot, int phaseTwoValue, List<Integer> acceptors, ExecutorService paxosExecutor) {

    Callable<Boolean> task = () -> {
      System.out.println("\n[PaxosCoordinator runPhaseTwo()] Entering runPhaseTwo()");
      
      int numberOfAcceptors = acceptors.size();
      PhaseTwoRequest phaseTwoRequest = PhaseTwoRequest.newBuilder()
          .setInstance(entryNumber)
          .setRequestBallot(ballot)
          .setValue(phaseTwoValue)
          .build();

      PhaseTwoResponseProcessor phaseTwoResponseProcessor = new PhaseTwoResponseProcessor();

      System.out.println("[PaxosCoordinator runPhaseTwo()] Sending PhaseTwoRequest: instance=" + entryNumber + ", ballot=" + ballot + ", value=" + phaseTwoValue);

      QuorumAwareResponseCollector<PhaseTwoReply> phaseTwoCollector = new QuorumAwareResponseCollector<>(numberOfAcceptors, phaseTwoResponseProcessor);
      for (int i = 0; i < numberOfAcceptors; i++) {
        int acceptorId = acceptors.get(i);
        QuorumAwareCollectorStreamObserver<PhaseTwoReply> phaseTwoObserver = new QuorumAwareCollectorStreamObserver<>(phaseTwoCollector, acceptorId);
        communicator.getPaxosStub(acceptors.get(i)).phaseTwo(phaseTwoRequest, phaseTwoObserver);
      }

      QuorumConfiguration ballotQuorum = new QuorumConfiguration(ballot, new HashSet<>(acceptors));
      phaseTwoCollector.addQuorumConfiguration(ballot, ballotQuorum);
    
      // wait for intersection with this ballot's quorum
      System.out.println("[PaxosCoordinator waitForSingleBallotQuorum()] Waiting for quorum intersection with acceptors of ballot " + ballot + "...");
      phaseTwoCollector.waitForBallotQuorum(ballot);

      if (!phaseTwoResponseProcessor.getAccepted()) {
        System.out.println("[PaxosCoordinator runPhaseTwo()] Phase 2 not accepted, aborting ballot.");
        this.ballotAborted = true;
        // update current ballot so leader loop learns about loss
        this.serverContext.setCurrentBallot(phaseTwoResponseProcessor.getMaxballot());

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
