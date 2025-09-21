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
        int ballot = this.serverContext.getCurrentBallot();
        int completedBallot = this.serverContext.getCompletedBallot(); // ignore until step 3

        List<Integer> acceptors = this.serverContext.getSchedule().acceptors(ballot);
        int quorumSize = this.serverContext.getSchedule().quorumSize(ballot);
        int numberOfAcceptors = acceptors.size();

        System.out.println("\n[PaxosCoordinator] Entering runPhases() for entryNumber=" + entryNumber);
        System.out.println("[PaxosCoordinator] Current ballot=" + ballot + ", completedBallot=" + completedBallot);
        if ((ballot > -1) && (requestRecord != null)
                && (this.serverContext.getSchedule().leader(ballot) == this.serverContext.getReplicaId())) {

            System.out.println("[PaxosCoordinator] I am the leader for requestId=" + requestRecord.getId());
            boolean ballotAborted = false;
            int phaseOneReadBallot = -1;
            int phaseTwoValue = requestRecord.getId(); // should be phaseOneProcessor.setValue(requestRecord.getId())

            // Paxos Phase One
            System.out.println("[PaxosCoordinator] Running Paxos Phase 1 for entryNumber=" + entryNumber);

            runPhaseOne(entryNumber, ballot, completedBallot, acceptors, numberOfAcceptors, phaseTwoValue); // ignore completedBallot until step 3

            // Paxos Phase Two
            if (ballotAborted == false) {
                System.out.println("[PaxosCoordinator] Running Paxos Phase 2 for entryNumber=" + entryNumber);

                runPhaseTwo(entryNumber, ballot, phaseTwoValue, acceptors, numberOfAcceptors, quorumSize);
                // ballot should not be this, because currentBallot might have changed in phase
                // 1 (this.serverContext.setCurrentBallot(maxballot))
                // so it should be this.serverContext.getCurrentBallot()
                // phaseTwoValue should be the returned value from phase 1 (runPhaseOne should
                // return it)
            }

            // After phase2
            if (ballotAborted == false) {
                this.serverContext.setCompletedBallot(ballot);
                nextEntry.setCommandId(phaseTwoValue);
                nextEntry.setDecided(true);
            }
        } else if (requestRecord == null) {
            System.out.println("[PaxosCoordinator] No request to process for entryNumber=" + entryNumber);
        } else {
            System.out.println("[PaxosCoordinator] I'm not the leader for ballot=" + ballot);
        }
    }

    private void runPhaseOne(int entryNumber, int ballot, int completedBallot, // Ignore completedBallot until step 3
            List<Integer> acceptors, int numberOfAcceptors, int phaseTwoValue) {
        // send phase1
        DidaMeetingsPaxos.PhaseOneRequest phaseOneRequest = DidaMeetingsPaxos.PhaseOneRequest
                .newBuilder()
                .setInstance(entryNumber)
                .setRequestBallot(ballot)
                .build();

        System.out.println("\n[PaxosCoordinator] Entering runPhaseOne()");
        System.out.println("[PaxosCoordinator] Sending PhaseOneRequest: instance=" + entryNumber + ", ballot=" + ballot);

        int lowBallot = Math.max(completedBallot, 0); // Ignore completedBallot until step 3
        int highBallot = ballot;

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

        phaseOneCollector.waitUntilDone(); // waitUntilDone differs from waitForQuorum is that the wait until done
                                           // executes until it receives acks or nacks form verybody, and the quorum is
                                           // for reveive a qquorum of acks, since his.received variable in the
                                           // functions only increments for addResonse
        if (phaseOneProcessor.getAccepted() == false) { // case of when there is another leader with highr ballot
            ballotAborted = true;
            int maxballot = phaseOneProcessor.getMaxballot();
            if (maxballot > this.serverContext.getCurrentBallot()) { // this "serverContext.getCurrentBallot()" can be
                                                                     // replaced by "ballot", since ballot is
                                                                     // initialised with
                                                                     // this.serverContext.getCurrentBallot() in
                                                                     // "runPhases()" and never changes
                this.serverContext.setCurrentBallot(maxballot);
                // we should also return phaseOneProcessor.getValue() because among the
                // responses we received, onNext() (with the updated logic to be implementd) at
                // this time has already changed that value to the value which was associated
                // with the received max value from the acceptors responses
            }
        } else if (phaseOneProcessor.getValballot() > -1)
            phaseTwoValue = phaseOneProcessor.getValue(); // should return phaseTwoValue as no higher value was read in
                                                          // phase 1 (back to runPhases())

        System.out.println("[PaxosCoordinator] Phase 1 ended: aborted=" + ballotAborted + ", readBallot="
                + phaseOneProcessor.getValballot() + ", value=" + phaseTwoValue);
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
