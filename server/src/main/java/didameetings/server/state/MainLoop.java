package didameetings.server.state;

import didameetings.DidaMeetingsPaxos;
import didameetings.DidaMeetingsPaxosServiceGrpc;
import didameetings.server.domain.paxos.PaxosInstance;
import didameetings.util.CollectorStreamObserver;
import didameetings.util.GenericResponseCollector;
import didameetings.util.PhaseOneBogusProcessor;
import didameetings.util.PhaseTwoResponseProcessor;
import io.grpc.ManagedChannel;
import didameetings.server.domain.meeting.*;
import didameetings.server.transport.ClusterCommunicator;

import java.util.ArrayList;
import java.util.List;

public class MainLoop implements Runnable {
  private final ServerState server_state;
  private final ClusterCommunicator communicator;

  private boolean has_work;
  private int next_log_entry;

  public MainLoop(ServerState state, ClusterCommunicator communicator) {
    this.server_state = state;
    this.communicator = communicator;
    this.has_work = false;
    this.next_log_entry = -1;
  }

  public void run() {
    while (true) {
      this.next_log_entry++;
      this.processEntry(this.next_log_entry);
    }
  }

  public synchronized void wakeup() {
    this.has_work = true;
    notify();
  }

  public synchronized void processEntry(int entry_number) {

    PaxosInstance next_entry = this.server_state.getPaxosLog().testAndSetEntry(entry_number);

    while (next_entry.isDecided() == false) {
      RequestRecord request_record = this.server_state.getReqHistory().getFirstPending();
      int ballot = this.server_state.getCurrentBallot();
      int completed_ballot = this.server_state.getCompletedBallot();

      List<Integer> acceptors = this.server_state.schedule.acceptors(ballot);
      int quorum = this.server_state.schedule.quorumSize(ballot);
      int n_acceptors = acceptors.size();

      if ((ballot > -1) && (request_record != null)
          && (this.server_state.schedule.leader(ballot) == this.server_state.getReplicaId())) {

        System.out.println("I am the leader for request with id " + request_record.getId());
        boolean ballot_aborted = false;
        int phase_one_readballot = -1;
        int phase_two_value = request_record.getId();

        // Paxos Phase One
        System.out.println("Going to run paxos phase 1");

        // send phase1
        DidaMeetingsPaxos.PhaseOneRequest.Builder phase_one_request_builder = DidaMeetingsPaxos.PhaseOneRequest
            .newBuilder();
        phase_one_request_builder.setInstance(entry_number);
        phase_one_request_builder.setRequestBallot(ballot);

        DidaMeetingsPaxos.PhaseOneRequest phase_one_request = phase_one_request_builder.build();
        System.out.println("Going to send phase 1" + phase_one_request);

        int low_ballot = Math.max(completed_ballot, 0);
        int high_ballot = ballot;

        // PhaseOneResponseProcessor phase_one_processor = new
        // PhaseOneResponseProcessor(this.server_state.scheduler, low_ballot,
        // high_ballot);
        PhaseOneBogusProcessor phase_one_processor = new PhaseOneBogusProcessor(this.server_state.schedule,
            low_ballot, high_ballot);

        ArrayList<DidaMeetingsPaxos.PhaseOneReply> phase_one_responses = new ArrayList<DidaMeetingsPaxos.PhaseOneReply>();
        GenericResponseCollector<DidaMeetingsPaxos.PhaseOneReply> phase_one_collector = new GenericResponseCollector<>(n_acceptors, phase_one_processor);

        for (int i = 0; i < n_acceptors; i++) {
          CollectorStreamObserver<DidaMeetingsPaxos.PhaseOneReply> phase_one_observer = new CollectorStreamObserver<DidaMeetingsPaxos.PhaseOneReply>(
              phase_one_collector);
          communicator.getStub(acceptors.get(i)).phaseOne(phase_one_request, phase_one_observer);
        }

        phase_one_collector.waitUntilDone();
        if (phase_one_processor.getAccepted() == false) {
          ballot_aborted = true;
          int maxballot = phase_one_processor.getMaxballot();
          if (maxballot > this.server_state.getCurrentBallot())
            this.server_state.setCurrentBallot(maxballot);
        } else if (phase_one_processor.getValballot() > -1)
          phase_two_value = phase_one_processor.getValue();

        System.out.println("Paxos phase 1 ended with aborted = " + ballot_aborted + " and read ballot = "
            + phase_one_processor.getValballot() + " and value " + phase_two_value);

        // Paxos Phase Two
        if (ballot_aborted == false) {
          System.out.println("Going to run paxos phase 2");

          // send phase2
          DidaMeetingsPaxos.PhaseTwoRequest.Builder phase_two_request = DidaMeetingsPaxos.PhaseTwoRequest
              .newBuilder();
          phase_two_request.setInstance(entry_number);
          phase_two_request.setRequestBallot(ballot);
          phase_two_request.setValue(phase_two_value);

          PhaseTwoResponseProcessor phase_two_processor = new PhaseTwoResponseProcessor(quorum);

          System.out.println("Calling peers with phase_two_request = " + phase_two_request);
          ArrayList<DidaMeetingsPaxos.PhaseTwoReply> phase_two_responses = new ArrayList<DidaMeetingsPaxos.PhaseTwoReply>();
          GenericResponseCollector<DidaMeetingsPaxos.PhaseTwoReply> phase_two_collector = new GenericResponseCollector<>(n_acceptors, phase_two_processor);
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
            this.server_state.setCurrentBallot(phase_two_processor.getMaxballot());
          }
          System.out.println("Paxos phase 2 ended with ballot_aborted = " + ballot_aborted);
        }

        // After phase2
        if (ballot_aborted == false) {
          this.server_state.setCompletedBallot(ballot);
          next_entry.setCommandId(phase_two_value);
          next_entry.setDecided(true);
        }
      }
      if (next_entry.isDecided() == false) {
        System.out.println("Entry not isDecided(): waiting");
        this.has_work = false;
        while (this.has_work == false) {
          try {
            wait();
          } catch (InterruptedException e) {
          }
        }
      }

    }

    System.out.println("Log entry with number " + this.next_log_entry + " has been isDecided() with command id = "
        + next_entry.getCommandId());
    RequestRecord request_record = this.server_state.getReqHistory().getIfPending(next_entry.getCommandId());
    // if I receive the paxos decision before the request
    while (request_record == null) {
      System.out.println("Record not available!");
      try {
        wait();
      } catch (InterruptedException e) {
      }
      request_record = this.server_state.getReqHistory().getIfPending(next_entry.getCommandId());
    }

    // exec request in entry
    // System.out.println("Going to process command with id = " +
    // next_entry.getCommandId());

    DidaMeetingsCommand command = request_record.getRequest();
    boolean result = false;

    DidaMeetingsAction action = command.getAction();

    // System.out.println("Action = " + action);
    switch (action) {
      case DidaMeetingsAction.OPEN:
        System.out.println("It is an open request with id = " + command.getMeetingId() + " and max = "
            + this.server_state.getMaxParticipants());
        result = this.server_state.getMeetingManager().open(command.getMeetingId(),
            this.server_state.getMaxParticipants());
        break;
      case DidaMeetingsAction.ADD:
        result = this.server_state.getMeetingManager().addAndClose(command.getMeetingId(),
            command.getParticipantId());
        break;
      case DidaMeetingsAction.TOPIC:
        result = this.server_state.getMeetingManager().setTopic(command.getMeetingId(), command.getParticipantId(),
            command.getTopicId());
        break;
      case DidaMeetingsAction.CLOSE:
        result = this.server_state.getMeetingManager().close(command.getMeetingId());
        break;
      case DidaMeetingsAction.DUMP:
        this.server_state.getMeetingManager().dump();
        result = true;
        break;
      default:
        result = false;
        System.err.println("*** Unknown command ****");
        break;
    }

    // sending response
    System.out.println(
        "Setting response for command with id = " + next_entry.getCommandId() + " with result = " + result);
    request_record.setResponse(result);
    this.server_state.getReqHistory().moveToProcessed(request_record.getId());
  }
}
