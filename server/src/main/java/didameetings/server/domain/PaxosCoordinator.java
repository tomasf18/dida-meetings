package didameetings.server.domain;

import java.util.ArrayList;
import java.util.List;

import didameetings.DidaMeetingsPaxos;
import didameetings.server.application.GrpcServerManagement;
import didameetings.server.state.ServerContext;
import didameetings.util.CollectorStreamObserver;
import didameetings.util.GenericResponseCollector;
import didameetings.util.PhaseOneBogusProcessor;
import didameetings.util.PhaseTwoResponseProcessor;

public class PaxosCoordinator {
    private final ServerContext serverContext;
    private final GrpcServerManagement communicator;
    private boolean ballotAborted;

    public PaxosCoordinator(ServerContext serverContext, GrpcServerManagement comm) {
        this.serverContext = serverContext;
        this.communicator = comm;
        this.ballotAborted = false;
    }

    public void runPhases(int entryNumber, PaxosInstance nextEntry) {

        RequestRecord requestRecord = this.serverContext.getReqHistory().getFirstPending();
        int currentBallot = this.serverContext.getCurrentBallot();
        int completedBallot = this.serverContext.getCompletedBallot(); // ignore until step 3

        List<Integer> acceptors = this.serverContext.getSchedule().acceptors(currentBallot);
        int quorumSize = this.serverContext.getSchedule().quorumSize(currentBallot);
        int numberOfAcceptors = acceptors.size();

        System.out.println("\n[PaxosCoordinator] Entering runPhases() for entryNumber=" + entryNumber);
        System.out.println("[PaxosCoordinator] Current ballot=" + currentBallot + ", completedBallot=" + completedBallot);

        if ((currentBallot > -1) && (requestRecord != null)
                && (this.serverContext.getSchedule().leader(currentBallot) == this.serverContext.getReplicaId())) {

            System.out.println("[PaxosCoordinator] I am the leader for requestId=" + requestRecord.getId());
            
            boolean ballotAborted = false;
            int phaseOneReadBallot = -1;
            
            int phaseTwoValue = requestRecord.getId(); // command ID (value) I want to propose
            System.out.println("[PaxosCoordinator] The value I want to propose for entryNumber=" + entryNumber + " is " + phaseTwoValue);
                    
            // Paxos Phase One
            System.out.println("[PaxosCoordinator] Running Paxos Phase 1 for entryNumber=" + entryNumber);

            phaseTwoValue = runPhaseOne(entryNumber, currentBallot, completedBallot, acceptors, numberOfAcceptors, phaseTwoValue); 

            // Paxos Phase Two
            if (ballotAborted == false) {
                System.out.println("[PaxosCoordinator] Running Paxos Phase 2 for entryNumber=" + entryNumber);
                // if it reaches here, it means currentBallot is unchanged and phaseTwoValue might be the one defined above or the one returned by phase 1
                runPhaseTwo(entryNumber, currentBallot, phaseTwoValue, acceptors, numberOfAcceptors, quorumSize);
            }

            // After phase2
            if (ballotAborted == false) {
                this.serverContext.setCompletedBallot(currentBallot);
                nextEntry.setCommandId(phaseTwoValue);
                nextEntry.setDecided(true);
            }
        } else if (requestRecord == null) {
            System.out.println("[PaxosCoordinator] No request to process for entryNumber=" + entryNumber);
        } else {
            System.out.println("[PaxosCoordinator] I'm not the leader for ballot=" + currentBallot);
        }
    }

    private int runPhaseOne(int entryNumber, int currentBallot, int completedBallot, // Ignore completedBallot until step 3
            List<Integer> acceptors, int numberOfAcceptors, int phaseTwoValue) {
        // send phase1
        DidaMeetingsPaxos.PhaseOneRequest phaseOneRequest = DidaMeetingsPaxos.PhaseOneRequest
                .newBuilder()
                .setInstance(entryNumber)
                .setRequestBallot(currentBallot)
                .build();

        System.out.println("\n[PaxosCoordinator] Entering runPhaseOne()");
        System.out.println("[PaxosCoordinator] Sending PhaseOneRequest: instance=" + entryNumber + ", ballot=" + currentBallot);

        int lowBallot = Math.max(completedBallot, 0); // Ignore completedBallot until step 3
        int highBallot = currentBallot; // we'll understand why these are renamed to lowBallot and highBallot in step 3

        PhaseOneBogusProcessor phaseOneProcessor = new PhaseOneBogusProcessor(this.serverContext.getSchedule(),
                lowBallot, highBallot);

        ArrayList<DidaMeetingsPaxos.PhaseOneReply> phaseOneResponses = new ArrayList<DidaMeetingsPaxos.PhaseOneReply>();
        GenericResponseCollector<DidaMeetingsPaxos.PhaseOneReply> phaseOneCollector = new GenericResponseCollector<>(
                numberOfAcceptors, phaseOneProcessor);

        for (int i = 0; i < numberOfAcceptors; i++) {
            CollectorStreamObserver<DidaMeetingsPaxos.PhaseOneReply> phaseOneObserver = new CollectorStreamObserver<DidaMeetingsPaxos.PhaseOneReply>(
                    phaseOneCollector);
            communicator.getStub(acceptors.get(i)).phaseOne(phaseOneRequest, phaseOneObserver);
        }

        phaseOneCollector.waitForQuorum(numberOfAcceptors / 2 + 1); // Where does waitUntilDone differ from waitForQuorum? The first one
                                                                    // executes until it receives acks or nacks form verybody, and the second one until
                                                                    // it receives a quorum of acks, since his "received" variable
                                                                    // only increments for addResponse
        if (phaseOneProcessor.getAccepted() == false) { // case of when there is another leader with higher ballot
            ballotAborted = true;
            int maxBallot = phaseOneProcessor.getMaxballot();
            if (maxBallot > this.serverContext.getCurrentBallot()) { 
                this.serverContext.setCurrentBallot(maxBallot);
            }
        } else if (phaseOneProcessor.getValballot() > -1) { // meaning that at least one acceptor had already accepted a value for this instance
            phaseTwoValue = phaseOneProcessor.getValue(); // so update phaseTwoValue to that value, overriding the one I wanted to propose
        }

        System.out.println("[PaxosCoordinator] Phase 1 ended: aborted=" + ballotAborted + ", readBallot="
                + phaseOneProcessor.getValballot() + ", value=" + phaseTwoValue);

        return phaseTwoValue;
    }

    private void runPhaseTwo(int entryNumber, int ballot, int phaseTwoValue, List<Integer> acceptors,
            int numberOfAcceptors, int quorumSize) {
        // send phase2
        DidaMeetingsPaxos.PhaseTwoRequest.Builder phaseTwoRequest = DidaMeetingsPaxos.PhaseTwoRequest
                .newBuilder();
        phaseTwoRequest.setInstance(entryNumber);
        phaseTwoRequest.setRequestBallot(ballot);
        phaseTwoRequest.setValue(phaseTwoValue);

        PhaseTwoResponseProcessor phaseTwoProcessor = new PhaseTwoResponseProcessor(quorumSize);

        System.out.println("\n[PaxosCoordinator] Entering runPhaseTwo()");
        System.out.println("[PaxosCoordinator] Sending PhaseTwoRequest: instance=" + entryNumber + ", ballot=" + ballot
                + ", value=" + phaseTwoValue);

        ArrayList<DidaMeetingsPaxos.PhaseTwoReply> phaseTwoResponses = new ArrayList<DidaMeetingsPaxos.PhaseTwoReply>();
        GenericResponseCollector<DidaMeetingsPaxos.PhaseTwoReply> phaseTwoCollector = new GenericResponseCollector<>(
                numberOfAcceptors, phaseTwoProcessor);
        for (int i = 0; i < numberOfAcceptors; i++) {
            CollectorStreamObserver<DidaMeetingsPaxos.PhaseTwoReply> phaseTwoObserver = new CollectorStreamObserver<DidaMeetingsPaxos.PhaseTwoReply>(
                    phaseTwoCollector);
            communicator.getStub(acceptors.get(i)).phaseTwo(phaseTwoRequest.build(),
                    phaseTwoObserver);
        }

        System.out.println("[PaxosCoordinator] Waiting for PhaseTwo responses...");
        phaseTwoCollector.waitUntilDone();
        if (phaseTwoProcessor.getAccepted() == false) {
            ballotAborted = true;
            this.serverContext.setCurrentBallot(phaseTwoProcessor.getMaxballot());
        }
        System.out.println("[PaxosCoordinator] Phase 2 ended: ballotAborted=" + ballotAborted);
    }
}
