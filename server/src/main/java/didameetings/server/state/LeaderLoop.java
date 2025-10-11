package didameetings.server.state;

import didameetings.server.application.GrpcServerManagement;
import didameetings.server.domain.PaxosCoordinator;
import didameetings.server.domain.RequestRecord;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletionService;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;

public class LeaderLoop implements Runnable {
  private final ServerContext serverContext;
  private final PaxosCoordinator paxosCoordinator;
  private final DebugMode debugMode;
  private final ExecutorService paxosExecutor;
  private final AtomicBoolean phaseTwoAborted;
  // for pipelined phase-2 monitoring
  private final CompletionService<Boolean> infinitePhase2CompletionService;
  private final List<Future<Boolean>> pendingPhase2Futures;
  private Future<?> phase2FutureWatcher;  // handle to watcher task

  public LeaderLoop(ServerContext state, GrpcServerManagement communicator, DebugMode debugMode) {
    this.serverContext = state;
    this.paxosCoordinator = new PaxosCoordinator(this.serverContext, communicator);
    this.debugMode = debugMode;
    this.paxosExecutor = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors());
    this.phaseTwoAborted = new AtomicBoolean(false);
    this.infinitePhase2CompletionService = new ExecutorCompletionService<>(paxosExecutor);
    this.pendingPhase2Futures = java.util.Collections.synchronizedList(new ArrayList<>());
    this.phase2FutureWatcher = null;
  }

  @Override
  public void run() {
    while (!Thread.currentThread().isInterrupted()) {
      
      if (!waitForLeadership()) {
        continue;
      }
      
      LeadershipContext context = initializeLeadershipContext();
      boolean phaseTwoSuccess = true;

      if (serverContext.isNewlyElected()) {
        phaseTwoSuccess = handleNewlyElectedLeader(context);
        if (!phaseTwoSuccess) {
          continue;
        }
      }

      // once recovery succeeded:
      serverContext.setCompletedBallot(serverContext.getCurrentBallot());
      
      synchronized (serverContext) {
        serverContext.notifyAll(); // notify all waiting threads that a new ballot is completed
      }
      
      updateLeadershipContext(context); // refresh acceptors and quorum size
      startPhase2Watcher();

      processRequestQueue(context);

      stopPhase2WatcherAndCancelPendingFutures();

    }
  }

  private boolean waitForLeadership() {
    if (!serverContext.amILeader()) {
      synchronized (this) {
        try {
          this.wait(); // releases monitor and waits
          return false;
        } catch (InterruptedException _) {
          Thread.currentThread().interrupt();
          return false;
        }
      }
    }
    return true;
  }

  private LeadershipParams getLeadershipParams() {
    int currentBallot = serverContext.getCurrentBallot();
    int completedBallot = serverContext.getCompletedBallot();
    List<Integer> acceptors = this.serverContext.getSchedule().acceptorsInRange(completedBallot, currentBallot);
    int quorumSize = this.serverContext.getSchedule().quorumSizeInRange(completedBallot, currentBallot);
    return new LeadershipParams(currentBallot, completedBallot, quorumSize, acceptors);
  }

  private LeadershipContext initializeLeadershipContext() {
    System.out.println("[LeaderLoop] I'm the leader");
    LeadershipParams params = getLeadershipParams();
    return new LeadershipContext(params.currentBallot, params.completedBallot, params.quorumSize, params.acceptors);
  }

  private void updateLeadershipContext(LeadershipContext context) {
    LeadershipParams params = getLeadershipParams();
    context.updateContext(params.currentBallot, params.completedBallot, params.quorumSize, params.acceptors);
  }

  private boolean handleNewlyElectedLeader(LeadershipContext context) {
    PaxosCoordinator.MultiPhaseOneResult phaseOneResult = paxosCoordinator.runMultiPhaseOne(context.getCurrentBallot(), context.getCompletedBallot(), context.getAcceptors(), context.getQuorumSize());
    serverContext.setNewlyElected(false);
    
    if (phaseOneResult.isSuccess()) {
      return executePhasesTwoForInstances(phaseOneResult, context);
    } else {
      System.out.println("[LeaderLoop run()] MultiPhaseOne failed, leadership lost");
      return false;
    }
  }

  private boolean executePhasesTwoForInstances(PaxosCoordinator.MultiPhaseOneResult phaseOneResult, LeadershipContext context) {
    Map<Integer, RequestRecord> phaseTwoAcceptedValues = phaseOneResult.getPhaseTwoAcceptedValues();
    Map<Integer, RequestRecord> phaseTwoFreeToProposeValues = phaseOneResult.getPhaseTwoFreeToProposeValues();

    // First, propose all phase two accepted values
    if (!executeConcurrentPhaseTwoForValues(phaseTwoAcceptedValues, "accepted", context)) {
      return false;
    }

    // Only after all accepted values are successfully processed, handle free to propose values
    return executeConcurrentPhaseTwoForValues(phaseTwoFreeToProposeValues, "free to propose", context);
  }

  private boolean executeConcurrentPhaseTwoForValues(Map<Integer, RequestRecord> values, String valueType, LeadershipContext context) {
    if (values.isEmpty()) return true;
    System.out.println("[LeaderLoop run()] Processing " + values.size() + " " + valueType + " values");

    phaseTwoAborted.set(false);
    int numberOfValues = values.size();
    CompletionService<Boolean> completionService = new ExecutorCompletionService<>(paxosExecutor);
    List<Future<Boolean>> allFutures = new ArrayList<>(numberOfValues);

    // submit all Phase2 tasks
    for (Map.Entry<Integer, RequestRecord> entry : values.entrySet()) {
      int instanceNumber = entry.getKey();
      RequestRecord phaseTwoReqRecord = entry.getValue();
      int phaseTwoValue = phaseTwoReqRecord.getId();
      Future<Boolean> futureReturn = paxosCoordinator.runPhaseTwoAsync(instanceNumber, context.getCurrentBallot(), phaseTwoValue, context.getAcceptors(), context.getQuorumSize(), paxosExecutor);
      allFutures.add(futureReturn);
      completionService.submit(() -> futureReturn.get()); // wrap to surface exceptions through CompletionService
    }

    // wait for completions, fail fast
    try {
      for (int i = 0; i < numberOfValues; i++) {
        Future<Boolean> finished = completionService.take(); // blocks until one task finishes
        Boolean phaseTwoSuccess = finished.get();
        if (!phaseTwoSuccess) {
          // abort: cancel remaining tasks
          phaseTwoAborted.set(true);
          for (Future<Boolean> fut : allFutures) fut.cancel(true);
          return false;
        }
      }
    } catch (InterruptedException interruptedException) {
      Thread.currentThread().interrupt();
      phaseTwoAborted.set(true);
      for (Future<Boolean> fut : allFutures) fut.cancel(true);
      return false;
    } catch (ExecutionException executionException) {
      // underlying task threw -> treat as abort
      phaseTwoAborted.set(true);
      for (Future<Boolean> fut : allFutures) fut.cancel(true);
      return false;
    }

    return true; // all succeeded
  }

  private void processRequestQueue(LeadershipContext context) {
    try {
      while (!Thread.currentThread().isInterrupted()) {
        if (!serverContext.amILeader()) break;                // stop if leadership lost
        if (phaseTwoAborted.get()) break;                     // stop if watcher detected abort
        
        RequestRecord requestRecord = waitForNextRequest();
        
        // prepare entry
        requestRecord.setBeingProcessed(true);
        int entryNumber = serverContext.getEntryNumber();
        this.serverContext.getPaxosLog().testAndSetEntry(entryNumber, serverContext.getCurrentBallot()); // immediately create an undecided entry
        serverContext.incrementEntryNumber();

        // non-blocking: submit Phase2 and register it for completion monitoring
        Future<Boolean> phase2Future = paxosCoordinator.runPhaseTwoAsync(
            entryNumber,
            context.getCurrentBallot(),
            requestRecord.getId(),
            context.getAcceptors(),
            context.getQuorumSize(),
            paxosExecutor
        );

        // track outstanding future
        pendingPhase2Futures.add(phase2Future);

        // submit a wrapper to the completion service so watcher can take() it when done
        infinitePhase2CompletionService.submit(() -> {
          try {
            return phase2Future.get(); // propagate true/false or throw -> ExecutionException for watcher to see
          } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            return false;
          }
        });

        // immediate check to stop quickly if watcher already set abort
        if (phaseTwoAborted.get()) {
          break;
        }
      }
    } catch (InterruptedException interruptedException) {
      Thread.currentThread().interrupt();
    }
  }

  private RequestRecord waitForNextRequest() throws InterruptedException {
    RequestHistory requestHistory = this.serverContext.getReqHistory();
    synchronized (requestHistory) {
      while ((requestHistory.getFirstAvailablePending()) == null) {
        requestHistory.wait();
      }
    }
    return requestHistory.getFirstAvailablePending();
  }

  private static class LeadershipParams {
    final int currentBallot;
    final int completedBallot;
    final int quorumSize;
    final List<Integer> acceptors;

    LeadershipParams(int currentBallot, int completedBallot, int quorumSize, List<Integer> acceptors) {
      this.currentBallot = currentBallot;
      this.completedBallot = completedBallot;
      this.quorumSize = quorumSize;
      this.acceptors = acceptors;
    }
  }

  private static class LeadershipContext {
    int currentBallot;
    int completedBallot;
    int quorumSize;
    List<Integer> acceptors;

    LeadershipContext(int currentBallot, int completedBallot, int quorumSize, List<Integer> acceptors) {
      this.currentBallot = currentBallot;
      this.completedBallot = completedBallot;
      this.quorumSize = quorumSize;
      this.acceptors = acceptors;
    }

    public int getCurrentBallot() {
      return currentBallot;
    }

    public int getCompletedBallot() {
      return completedBallot;
    }

    public int getQuorumSize() {
      return quorumSize;
    }

    public List<Integer> getAcceptors() {
      return acceptors;
    }

    public void updateContext(int currentBallot, int completedBallot, int quorumSize, List<Integer> acceptors) {
      this.currentBallot = currentBallot;
      this.completedBallot = completedBallot;
      this.quorumSize = quorumSize;
      this.acceptors = acceptors;
    }
  }

  private void startPhase2Watcher() {
    // reset abort flag just in case
    phaseTwoAborted.set(false);

    // launch a watcher task that waits for completions and reacts to failures
    phase2FutureWatcher = paxosExecutor.submit(() -> {
      try {
        while (!Thread.currentThread().isInterrupted() && !phaseTwoAborted.get() && serverContext.amILeader()) {
          Future<Boolean> completedWrapper = infinitePhase2CompletionService.take(); // blocks until next completion wrapper finishes
          boolean phaseTwoSuccess;
          try {
            phaseTwoSuccess = completedWrapper.get(); // unwrap result (this calls the underlying runPhaseTwo future.get())
          } catch (ExecutionException executionException) {
            phaseTwoSuccess = false; // treat exceptions as failure
          }
          if (!phaseTwoSuccess) {
            phaseTwoAborted.set(true);
            // cancel outstanding Phase-2s
            synchronized (pendingPhase2Futures) {
              for (Future<Boolean> f : pendingPhase2Futures) {
                f.cancel(true);
              }
              pendingPhase2Futures.clear();
            }
            break;
          } else {
            // remove completed futures from pending list (best-effort)
            synchronized (pendingPhase2Futures) {
              // remove completed entries (there may be duplicates, matching by isDone())
              pendingPhase2Futures.removeIf(Future::isDone);
            }
          }
        }
      } catch (InterruptedException ie) {
        Thread.currentThread().interrupt();
        phaseTwoAborted.set(true);
      }
    });
  }

  private void stopPhase2WatcherAndCancelPendingFutures() {
    // cancel watcher
    if (phase2FutureWatcher != null) {
      phase2FutureWatcher.cancel(true);
      phase2FutureWatcher = null;
    }
    // cancel pending phase-2 futures
    synchronized (pendingPhase2Futures) {
      for (Future<Boolean> f : pendingPhase2Futures) {
        f.cancel(true);
      }
      pendingPhase2Futures.clear();
    }
    // drain completion service: best-effort (avoid blocking)
    // no direct way to drain ExecutorCompletionService, but clearing pendingFutures is enough
    phaseTwoAborted.set(false);
  }

}