package didameetings.server.transport;

import didameetings.DidaMeetingsPaxosServiceGrpc;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;

import java.util.List;

public class ClusterCommunicator {

    private final String[] targets;
    private final ManagedChannel[] channels;
    private final DidaMeetingsPaxosServiceGrpc.DidaMeetingsPaxosServiceStub[] asyncStubs;

    public ClusterCommunicator(List<Integer> participantIds, int basePort) {
        int n = participantIds.size();
        this.targets = new String[n];
        this.channels = new ManagedChannel[n];
        this.asyncStubs = new DidaMeetingsPaxosServiceGrpc.DidaMeetingsPaxosServiceStub[n];

        for (int i = 0; i < n; i++) {
            int port = basePort + participantIds.get(i);
            targets[i] = "localhost:" + port;

            channels[i] = ManagedChannelBuilder.forTarget(targets[i])
                    .usePlaintext()
                    .build();

            asyncStubs[i] = DidaMeetingsPaxosServiceGrpc.newStub(channels[i]);
        }
    }

    public DidaMeetingsPaxosServiceGrpc.DidaMeetingsPaxosServiceStub getStub(int i) {
        return asyncStubs[i];
    }

    public String[] getTargets() {
        return targets;
    }

    public void shutdownAll() {
        for (ManagedChannel c : channels) {
            c.shutdown();
        }
    }
}
