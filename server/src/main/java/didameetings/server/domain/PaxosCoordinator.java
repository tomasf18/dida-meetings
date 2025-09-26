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
    private final Map<Integer, Integer> phaseTwoValues; // instanceNumber -> phaseTwoValue
    
    public MultiPhaseOneResult(boolean success, Map<Integer, Integer> phaseTwoValues) {
      this.success = success;
      this.phaseTwoValues = phaseTwoValues;
    }
    
    public boolean isSuccess() {
      return success;
    }
    
    // sort by instanceNumber ascending
    public Map<Integer, Integer> getPhaseTwoValues() {
      return phaseTwoValues.entrySet()
      .stream()
      .sorted(Map.Entry.comparingByKey())
      .collect(
        HashMap::new,
        (m, e) -> m.put(e.getKey(), e.getValue()),
        HashMap::putAll
      );
    }
  }
  private final ServerContext serverContext;
  private final GrpcServerManagement communicator;
  private boolean ballotAborted;
  //private int nextEntry;

  public PaxosCoordinator(ServerContext serverContext, GrpcServerManagement comm) {
    this.serverContext = serverContext;
    this.communicator = comm;
    this.ballotAborted = false;
    //this.nextEntry = 0;
  }

//  public int getNextEntry() {
//    return this.nextEntry;
//  }

//  public void runPhases(int entryNumber, PaxosInstance nextEntry) {
//
//    RequestRecord requestRecord = this.serverContext.getReqHistory().getFirstPending();
//    int currentBallot = this.serverContext.getCurrentBallot();
//    int completedBallot = this.serverContext.getCompletedBallot(); // ignore until step 3
//
//    List<Integer> acceptors = this.serverContext.getSchedule().acceptors(currentBallot);
//    int quorumSize = this.serverContext.getSchedule().quorumSize(currentBallot);
//    int numberOfAcceptors = acceptors.size();
//
//    System.out.println("\n[PaxosCoordinator] Entering runPhases() for entryNumber=" + entryNumber);
//    System.out.println("[PaxosCoordinator] Current ballot=" + currentBallot + ", completedBallot=" + completedBallot);
//
//    if ((currentBallot > -1) && (requestRecord != null)
//        && (this.serverContext.getSchedule().leader(currentBallot) == this.serverContext.getReplicaId())) {
//
//      System.out.println("[PaxosCoordinator] I am the leader for requestId=" + requestRecord.getId());
//
//      this.ballotAborted = false;
//      //int phaseOneReadBallot = -1; // not yet known...
//
//      int phaseTwoValue = requestRecord.getId(); // command ID (value) I want to propose
//      System.out.println("[PaxosCoordinator] The value I want to propose for entryNumber=" + entryNumber + " is " + phaseTwoValue);
//
//      // Paxos Phase One
//      System.out.println("[PaxosCoordinator] Running Paxos Phase 1 for entryNumber=" + entryNumber);
//
//      /* If the current configuration is config_0, and we are the first replica,
//          then we can derive that no other leaders have existed. Therefore, we don't need to probe the network
//          and can skip phase one altogether
//       */
//      if (this.serverContext.getReplicaId() != 0 || currentBallot != 0) {
//        phaseTwoValue = runPhaseOne(entryNumber, currentBallot, completedBallot, acceptors, numberOfAcceptors, phaseTwoValue);
//      }
//
//      // Paxos Phase Two
//      if (!this.ballotAborted) {
//        System.out.println("[PaxosCoordinator] Running Paxos Phase 2 for entryNumber=" + entryNumber);
//        // if it reaches here, it means currentBallot is unchanged and phaseTwoValue might be the one defined above or the one returned by phase 1
//        runPhaseTwo(entryNumber, currentBallot, phaseTwoValue, acceptors, numberOfAcceptors, quorumSize);
//      }
//
//      // After phase2
//      if (!this.ballotAborted) {
//        this.serverContext.setCompletedBallot(currentBallot);
//        nextEntry.setCommandId(phaseTwoValue);
//        nextEntry.setDecided(true);
//      }
//    } else if (requestRecord == null) {
//      System.out.println("[PaxosCoordinator] No request to process for entryNumber=" + entryNumber);
//    } else {
//      System.out.println("[PaxosCoordinator] I'm not the leader for ballot=" + currentBallot);
//    }
//    return entryNumber;
//  }

  public MultiPhaseOneResult runMultiPhaseOne(int currentBallot, List<Integer> acceptors, int numberOfAcceptors, int quorumSize) {
    // TODO leader verification

    System.out.println("\n[PaxosCoordinator] Entering runMultiPhaseOne()");
    
    Map<Integer, Integer> phaseTwoValues = new HashMap<>(); // instanceNumber -> phaseTwoValue
    
    ArrayList<Integer> undecidedInstances = new ArrayList<>();
    // I only want to learn about undecided instances
    for (int i = 0; i < serverContext.getPaxosLog().length(); i++) {
      if (!serverContext.getPaxosLog().getEntry(i).isDecided()) {
        undecidedInstances.add(i);
      }
    }
    
    MultiPaxosRequest multiPaxosRequest = MultiPaxosRequest
    .newBuilder()
    .setRequestBallot(currentBallot)
    .addAllUnDecidedInstances(undecidedInstances)
    .build();

    System.out.println("[PaxosCoordinator] Sending MultiPaxosRequest: ballot = " + currentBallot + ", undecidedInstances: ");
    for (int inst : undecidedInstances) {
      System.out.println(inst);
    }

    MultiPaxosResponseProcessor multiPaxosResponseProcessor = new MultiPaxosResponseProcessor(undecidedInstances);
    GenericResponseCollector<MultiPaxosReply> multiPaxosCollector = new GenericResponseCollector<>(numberOfAcceptors,
        multiPaxosResponseProcessor);

    for (int i = 0; i < numberOfAcceptors; i++) {
      CollectorStreamObserver<MultiPaxosReply> multiPaxosObserver = new CollectorStreamObserver<>(multiPaxosCollector);
      communicator.getStub(acceptors.get(i)).multiPaxos(multiPaxosRequest, multiPaxosObserver);
    }

    multiPaxosCollector.waitForQuorum(this.serverContext.getSchedule().quorumSize(currentBallot));
    if (!multiPaxosResponseProcessor.getAccepted()) { // there is another leader with a higher ballot
      System.out.println("[PaxosCoordinator] MultiPaxos Phase 1 not accepted, aborting ballot.");
      this.ballotAborted = true;
      int maxBallot = multiPaxosResponseProcessor.getMaxBallot();
      if (maxBallot > this.serverContext.getCurrentBallot()) {
        this.serverContext.setCurrentBallot(maxBallot);
      }
      return new MultiPhaseOneResult(false, new HashMap<>()); // ballot was aborted, return empty map (no phase two values)
    } else { // prepare each instance's phase two
    int lastDecidedInstance = multiPaxosResponseProcessor.getLastDecided();
    System.out.println("[PaxosCoordinator] MultiPaxos Phase 1 accepted, preparing Phase 2. New leader's last unknown decided instance received: " + lastDecidedInstance);
      Map<Integer, MultiPaxosResponseProcessor.InstanceState> instancesState = multiPaxosResponseProcessor.getInstances();
      for (Map.Entry<Integer, MultiPaxosResponseProcessor.InstanceState> instance : instancesState.entrySet()) {
        int instanceNumber = instance.getKey();
        int instanceLastWriteBallot = instance.getValue().getValBallot(); // always <= currentBallot
        int instanceValue = instance.getValue().getValue();
        System.out.println("[PaxosCoordinator] Preparing Phase 2 for instance " + instanceNumber + ": lastWriteBallot=" + instanceLastWriteBallot + ", value=" + instanceValue);
        if (instanceLastWriteBallot > -1) { // at least one acceptor had already accepted a value for this instance
          phaseTwoValues.put(instanceNumber, instanceValue); // so update phaseTwoValue to that value, overriding the one I wanted to propose
        } else if (instanceNumber < lastDecidedInstance) {
          phaseTwoValues.put(instanceNumber, -1); // no-op, because majority answered with no accepted value and there was a later decided instance
        } else {
          RequestRecord requestRecord = this.serverContext.getReqHistory().getFirstAvailablePending(); // I can propose any pending request
          if (requestRecord != null) {
            requestRecord.setBeingProcessed(true); // Mark as being processed to avoid reuse
            phaseTwoValues.put(instanceNumber, requestRecord.getId()); // command ID (value) I want to propose
          } else {
            phaseTwoValues.put(instanceNumber, -1); // no-op value when no pending request-> this way: majority answered with no accepted value, I can propose no-op for this instance
          }
        }
      }
      return new MultiPhaseOneResult(true, phaseTwoValues); // success, return the phase two values
    }
  }

  // private int runPhaseOne(int entryNumber, int currentBallot, int completedBallot, // Ignore completedBallot until step 3
  //                         List<Integer> acceptors, int numberOfAcceptors, int phaseTwoValue) {
  //   // send phase1
  //   PhaseOneRequest phaseOneRequest = PhaseOneRequest
  //       .newBuilder()
  //       .setInstance(entryNumber)
  //       .setRequestBallot(currentBallot)
  //       .build();

  //   System.out.println("\n[PaxosCoordinator] Entering runPhaseOne()");
  //   System.out.println("[PaxosCoordinator] Sending PhaseOneRequest: instance=" + entryNumber + ", ballot=" + currentBallot);

  //   int lowBallot = Math.max(completedBallot, 0); // Ignore completedBallot until step 3
  //   int highBallot = currentBallot; // we'll understand why these are renamed to lowBallot and highBallot in step 3

  //   PhaseOneResponseProcessor phaseOneResponseProcessor = new PhaseOneResponseProcessor(this.serverContext.getSchedule(),
  //       lowBallot, highBallot);

  //   GenericResponseCollector<PhaseOneReply> phaseOneCollector = new GenericResponseCollector<>(
  //       numberOfAcceptors, phaseOneResponseProcessor);

  //   for (int i = 0; i < numberOfAcceptors; i++) {
  //     CollectorStreamObserver<PhaseOneReply> phaseOneObserver = new CollectorStreamObserver<>(phaseOneCollector);
  //     communicator.getStub(acceptors.get(i)).phaseOne(phaseOneRequest, phaseOneObserver);
  //   }

  //   phaseOneCollector.waitForQuorum(serverContext.getSchedule().quorumSize(currentBallot));
  //   if (!phaseOneResponseProcessor.getAccepted()) { // case of when there is another leader with higher ballot
  //     this.ballotAborted = true;
  //     int maxBallot = phaseOneResponseProcessor.getMaxballot();
  //     if (maxBallot > this.serverContext.getCurrentBallot()) {
  //       this.serverContext.setCurrentBallot(maxBallot);
  //     }
  //   } else if (phaseOneResponseProcessor.getValballot() > -1) { // meaning that at least one acceptor had already accepted a value for this instance
  //     phaseTwoValue = phaseOneResponseProcessor.getValue(); // so update phaseTwoValue to that value, overriding the one I wanted to propose
  //   }

  //   System.out.println("[PaxosCoordinator] Phase 1 ended: aborted=" + this.ballotAborted + ", readBallot="
  //       + phaseOneResponseProcessor.getValballot() + ", value=" + phaseTwoValue);

  //   return phaseTwoValue;
  // }

  public boolean runPhaseTwo(int entryNumber, int ballot, int phaseTwoValue, List<Integer> acceptors,
                           int numberOfAcceptors, int quorumSize) {

    PhaseTwoRequest phaseTwoRequest = PhaseTwoRequest.newBuilder()
        .setInstance(entryNumber)
        .setRequestBallot(ballot)
        .setValue(phaseTwoValue)
        .build();

    PhaseTwoResponseProcessor phaseTwoProcessor = new PhaseTwoResponseProcessor(quorumSize);

    System.out.println("\n[PaxosCoordinator] Entering runPhaseTwo()");
    System.out.println("[PaxosCoordinator] Sending PhaseTwoRequest: instance=" + entryNumber + ", ballot=" + ballot
        + ", value=" + phaseTwoValue);

    GenericResponseCollector<PhaseTwoReply> phaseTwoCollector = new GenericResponseCollector<>(numberOfAcceptors, phaseTwoProcessor);
    for (int i = 0; i < numberOfAcceptors; i++) {
      CollectorStreamObserver<PhaseTwoReply> phaseTwoObserver = new CollectorStreamObserver<>(phaseTwoCollector);
      communicator.getStub(acceptors.get(i)).phaseTwo(phaseTwoRequest, phaseTwoObserver);
    }

    System.out.println("[PaxosCoordinator] Waiting for PhaseTwo responses...");
    phaseTwoCollector.waitForQuorum(serverContext.getSchedule().quorumSize(ballot));
    if (!phaseTwoProcessor.getAccepted()) {
      this.ballotAborted = true;
      this.serverContext.setCurrentBallot(phaseTwoProcessor.getMaxballot());
      
      // Reset beingProcessed flag for the request that failed in Phase 2
      // Find the request that corresponds to this phaseTwoValue (command ID)
      RequestRecord failedRequest = this.serverContext.getReqHistory().getRequestRecord(phaseTwoValue);
      if (failedRequest != null) {
        failedRequest.setBeingProcessed(false);
      }
    }
    System.out.println("[PaxosCoordinator] Phase 2 ended: ballotAborted=" + this.ballotAborted);
    return !this.ballotAborted;
  }
}
