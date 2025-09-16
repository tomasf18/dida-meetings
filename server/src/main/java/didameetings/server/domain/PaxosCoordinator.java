package didameetings.server.domain;

import java.util.ArrayList;
import java.util.List;

import didameetings.DidaMeetingsPaxos;
import didameetings.server.application.CommunicationManager;
import didameetings.server.state.ServerContext;
import didameetings.util.CollectorStreamObserver;
import didameetings.util.GenericResponseCollector;
import didameetings.util.PhaseOneBogusProcessor;
import didameetings.util.PhaseTwoResponseProcessor;

public class PaxosCoordinator {
    private final ServerContext ctx;
    private final CommunicationManager communicator;
    private boolean ballot_aborted;

    public PaxosCoordinator(ServerContext ctx, CommunicationManager comm) {
        this.ctx = ctx;
        this.communicator = comm;
        this.ballot_aborted = false;
    }

    public void runPhases(int entry_number, PaxosInstance next_entry) {

        RequestRecord request_record = this.ctx.getReqHistory().getFirstPending();
        int ballot = this.ctx.getCurrentBallot();
        int completed_ballot = this.ctx.getCompletedBallot();

        List<Integer> acceptors = this.ctx.getSchedule().acceptors(ballot);
        int quorum = this.ctx.getSchedule().quorumSize(ballot);
        int n_acceptors = acceptors.size();

        if ((ballot > -1) && (request_record != null)
                && (this.ctx.getSchedule().leader(ballot) == this.ctx.getReplicaId())) {

            System.out.println("I am the leader for request with id " + request_record.getId());
            boolean ballot_aborted = false;
            int phase_one_readballot = -1;
            int phase_two_value = request_record.getId();

            // Paxos Phase One
            System.out.println("Going to run paxos phase 1");

            runPhaseOne(entry_number, ballot, completed_ballot, acceptors, n_acceptors, phase_two_value);

            // Paxos Phase Two
            if (ballot_aborted == false) {
                System.out.println("Going to run paxos phase 2");

                runPhaseTwo(entry_number, ballot, phase_two_value, acceptors, n_acceptors, quorum);
            }

            // After phase2
            if (ballot_aborted == false) {
                this.ctx.setCompletedBallot(ballot);
                next_entry.setCommandId(phase_two_value);
                next_entry.setDecided(true);
            }
        }
    }

    private void runPhaseOne(int entry_number, int ballot, int completed_ballot, List<Integer> acceptors,
            int n_acceptors, int phase_two_value) {
        // send phase1
        DidaMeetingsPaxos.PhaseOneRequest.Builder phase_one_request_builder = DidaMeetingsPaxos.PhaseOneRequest
                .newBuilder();
        phase_one_request_builder.setInstance(entry_number);
        phase_one_request_builder.setRequestBallot(ballot);

        DidaMeetingsPaxos.PhaseOneRequest phase_one_request = phase_one_request_builder.build();
        System.out.println("Going to send phase 1" + phase_one_request);

        int low_ballot = Math.max(completed_ballot, 0);
        int high_ballot = ballot;

        PhaseOneBogusProcessor phase_one_processor = new PhaseOneBogusProcessor(this.ctx.getSchedule(),
                low_ballot, high_ballot);

        ArrayList<DidaMeetingsPaxos.PhaseOneReply> phase_one_responses = new ArrayList<DidaMeetingsPaxos.PhaseOneReply>();
        GenericResponseCollector<DidaMeetingsPaxos.PhaseOneReply> phase_one_collector = new GenericResponseCollector<>(
                n_acceptors, phase_one_processor);

        for (int i = 0; i < n_acceptors; i++) {
            CollectorStreamObserver<DidaMeetingsPaxos.PhaseOneReply> phase_one_observer = new CollectorStreamObserver<DidaMeetingsPaxos.PhaseOneReply>(
                    phase_one_collector);
            communicator.getStub(acceptors.get(i)).phaseOne(phase_one_request, phase_one_observer);
        }

        phase_one_collector.waitUntilDone();
        if (phase_one_processor.getAccepted() == false) {
            ballot_aborted = true;
            int maxballot = phase_one_processor.getMaxballot();
            if (maxballot > this.ctx.getCurrentBallot())
                this.ctx.setCurrentBallot(maxballot);
        } else if (phase_one_processor.getValballot() > -1)
            phase_two_value = phase_one_processor.getValue();

        System.out.println("Paxos phase 1 ended with aborted = " + ballot_aborted + " and read ballot = "
                + phase_one_processor.getValballot() + " and value " + phase_two_value);
    }

    private void runPhaseTwo(int entry_number, int ballot, int phase_two_value, List<Integer> acceptors,
            int n_acceptors, int quorum) {
        // send phase2
        DidaMeetingsPaxos.PhaseTwoRequest.Builder phase_two_request = DidaMeetingsPaxos.PhaseTwoRequest
                .newBuilder();
        phase_two_request.setInstance(entry_number);
        phase_two_request.setRequestBallot(ballot);
        phase_two_request.setValue(phase_two_value);

        PhaseTwoResponseProcessor phase_two_processor = new PhaseTwoResponseProcessor(quorum);

        System.out.println("Calling peers with phase_two_request = " + phase_two_request);
        ArrayList<DidaMeetingsPaxos.PhaseTwoReply> phase_two_responses = new ArrayList<DidaMeetingsPaxos.PhaseTwoReply>();
        GenericResponseCollector<DidaMeetingsPaxos.PhaseTwoReply> phase_two_collector = new GenericResponseCollector<>(
                n_acceptors, phase_two_processor);
        for (int i = 0; i < n_acceptors; i++) {
            CollectorStreamObserver<DidaMeetingsPaxos.PhaseTwoReply> phase_two_observer = new CollectorStreamObserver<DidaMeetingsPaxos.PhaseTwoReply>(
                    phase_two_collector);
            communicator.getStub(acceptors.get(i)).phaseTwo(phase_two_request.build(),
                    phase_two_observer);
        }

        System.out.println("Waiting for responses...");
        phase_two_collector.waitUntilDone();
        if (phase_two_processor.getAccepted() == false) {
            ballot_aborted = true;
            this.ctx.setCurrentBallot(phase_two_processor.getMaxballot());
        }
        System.out.println("Paxos phase 2 ended with ballot_aborted = " + ballot_aborted);
    }
}
