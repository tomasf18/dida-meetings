package didameetings.server.application;

import didameetings.DidaMeetingsPaxosServiceGrpc;
import didameetings.DidaMeetingsTopicServiceGrpc;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;

import java.util.List;

public class GrpcServerManagement {

    private final String[] targets;
    private final ManagedChannel[] channels;
    private final DidaMeetingsPaxosServiceGrpc.DidaMeetingsPaxosServiceStub[] asyncPaxosStubs;
    private final DidaMeetingsTopicServiceGrpc.DidaMeetingsTopicServiceStub[] asyncTopicStubs;

    public GrpcServerManagement(List<Integer> participantIds, int basePort) {
        int n = participantIds.size();
        this.targets = new String[n];
        this.channels = new ManagedChannel[n];
        this.asyncPaxosStubs = new DidaMeetingsPaxosServiceGrpc.DidaMeetingsPaxosServiceStub[n];
        this.asyncTopicStubs = new DidaMeetingsTopicServiceGrpc.DidaMeetingsTopicServiceStub[n];

        for (int i = 0; i < n; i++) {
            int port = basePort + participantIds.get(i);
            targets[i] = "localhost:" + port;

            channels[i] = ManagedChannelBuilder.forTarget(targets[i])
                    .usePlaintext()
                    .build();

            asyncPaxosStubs[i] = DidaMeetingsPaxosServiceGrpc.newStub(channels[i]);
            asyncTopicStubs[i] = DidaMeetingsTopicServiceGrpc.newStub(channels[i]);
        }
    }

    public DidaMeetingsPaxosServiceGrpc.DidaMeetingsPaxosServiceStub getPaxosStub(int i) {
        return asyncPaxosStubs[i];
    }

    public DidaMeetingsTopicServiceGrpc.DidaMeetingsTopicServiceStub getTopicStub(int i) {
        return asyncTopicStubs[i];
    }
    
    public String[] getTargets() {
        return targets;
    }
}
