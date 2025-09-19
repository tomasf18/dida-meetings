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
    private final ServerContext ctx;
    private final GrpcServerManagement communicator;
    private boolean ballotAborted;

    public PaxosCoordinator(ServerContext ctx, GrpcServerManagement comm) {
        this.ctx = ctx;
        this.communicator = comm;
        this.ballotAborted = false;
    }

    public void runPhases(int entryNumber, PaxosInstance nextEntry) {

        RequestRecord requestRecord = this.ctx.getReqHistory().getFirstPending();
        int ballot = this.ctx.getCurrentBallot();
        int completedBallot = this.ctx.getCompletedBallot();

        List<Integer> acceptors = this.ctx.getSchedule().acceptors(ballot);
        int quorum = this.ctx.getSchedule().quorumSize(ballot);
        int numberOfAcceptors = acceptors.size();

        if ((ballot > -1) && (requestRecord != null)
                && (this.ctx.getSchedule().leader(ballot) == this.ctx.getReplicaId())) {

            System.out.println("I am the leader for request with id " + requestRecord.getId());
            boolean ballotAborted = false;
            int phaseOneReadBallot = -1;
            int phaseTwoValue = requestRecord.getId();

            // Paxos Phase One
            System.out.println("Going to run paxos phase 1");

            runPhaseOne(entryNumber, ballot, completedBallot, acceptors, numberOfAcceptors, phaseTwoValue);

            // Paxos Phase Two
            if (ballotAborted == false) {
                System.out.println("Going to run paxos phase 2");

                runPhaseTwo(entryNumber, ballot, phaseTwoValue, acceptors, numberOfAcceptors, quorum);
            }

            // After phase2
            if (ballotAborted == false) {
                this.ctx.setCompletedBallot(ballot);
                nextEntry.setCommandId(phaseTwoValue);
                nextEntry.setDecided(true);
            }
        }
    }

    private void runPhaseOne(int entryNumber, int ballot, int completedBallot, List<Integer> acceptors,
            int numberOfAcceptors, int phaseTwoValue) {
        // send phase1
        DidaMeetingsPaxos.PhaseOneRequest.Builder phaseOneRequestBuilder = DidaMeetingsPaxos.PhaseOneRequest
                .newBuilder();
        phaseOneRequestBuilder.setInstance(entryNumber);
        phaseOneRequestBuilder.setRequestBallot(ballot);

        DidaMeetingsPaxos.PhaseOneRequest phaseOneRequest = phaseOneRequestBuilder.build();
        System.out.println("Going to send phase 1" + phaseOneRequest);

        int lowBallot = Math.max(completedBallot, 0);
        int highBallot = ballot;

        PhaseOneBogusProcessor phaseOneProcessor = new PhaseOneBogusProcessor(this.ctx.getSchedule(),
                lowBallot, highBallot);

        ArrayList<DidaMeetingsPaxos.PhaseOneReply> phase_one_responses = new ArrayList<DidaMeetingsPaxos.PhaseOneReply>();
        GenericResponseCollector<DidaMeetingsPaxos.PhaseOneReply> phase_one_collector = new GenericResponseCollector<>(
                numberOfAcceptors, phaseOneProcessor);

        for (int i = 0; i < numberOfAcceptors; i++) {
            CollectorStreamObserver<DidaMeetingsPaxos.PhaseOneReply> phase_one_observer = new CollectorStreamObserver<DidaMeetingsPaxos.PhaseOneReply>(
                    phase_one_collector);
            communicator.getStub(acceptors.get(i)).phaseOne(phaseOneRequest, phase_one_observer);
        }

        phase_one_collector.waitUntilDone();
        if (phaseOneProcessor.getAccepted() == false) {
            ballotAborted = true;
            int maxballot = phaseOneProcessor.getMaxballot();
            if (maxballot > this.ctx.getCurrentBallot())
                this.ctx.setCurrentBallot(maxballot);
        } else if (phaseOneProcessor.getValballot() > -1)
            phaseTwoValue = phaseOneProcessor.getValue();

        System.out.println("Paxos phase 1 ended with aborted = " + ballotAborted + " and read ballot = "
                + phaseOneProcessor.getValballot() + " and value " + phaseTwoValue);
    }

    private void runPhaseTwo(int entryNumber, int ballot, int phaseTwoValue, List<Integer> acceptors,
            int numberOfAcceptors, int quorum) {
        // send phase2
        DidaMeetingsPaxos.PhaseTwoRequest.Builder phaseTwoRequest = DidaMeetingsPaxos.PhaseTwoRequest
                .newBuilder();
        phaseTwoRequest.setInstance(entryNumber);
        phaseTwoRequest.setRequestBallot(ballot);
        phaseTwoRequest.setValue(phaseTwoValue);

        PhaseTwoResponseProcessor phaseTwoProcessor = new PhaseTwoResponseProcessor(quorum);

        System.out.println("Calling peers with phaseTwoRequest = " + phaseTwoRequest);
        ArrayList<DidaMeetingsPaxos.PhaseTwoReply> phaseTwoResponses = new ArrayList<DidaMeetingsPaxos.PhaseTwoReply>();
        GenericResponseCollector<DidaMeetingsPaxos.PhaseTwoReply> phaseTwoCollector = new GenericResponseCollector<>(
                numberOfAcceptors, phaseTwoProcessor);
        for (int i = 0; i < numberOfAcceptors; i++) {
            CollectorStreamObserver<DidaMeetingsPaxos.PhaseTwoReply> phaseTwoObserver = new CollectorStreamObserver<DidaMeetingsPaxos.PhaseTwoReply>(
                    phaseTwoCollector);
            communicator.getStub(acceptors.get(i)).phaseTwo(phaseTwoRequest.build(),
                    phaseTwoObserver);
        }

        System.out.println("Waiting for responses...");
        phaseTwoCollector.waitUntilDone();
        if (phaseTwoProcessor.getAccepted() == false) {
            ballotAborted = true;
            this.ctx.setCurrentBallot(phaseTwoProcessor.getMaxballot());
        }
        System.out.println("Paxos phase 2 ended with ballotAborted = " + ballotAborted);
    }
}
