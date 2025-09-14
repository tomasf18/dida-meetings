package didameetings.app.domain;

import didameetings.DidaMeetingsMainServiceGrpc;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;

public class GrpcClientManager {
    private String[] targets;
    private ManagedChannel[] channels;
    private DidaMeetingsMainServiceGrpc.DidaMeetingsMainServiceStub[] asyncStubs;
    private int numberOfServers;

    public GrpcClientManager(String host, int port, int numberOfServers) { 
        this.numberOfServers = numberOfServers;
        this.targets = new String[numberOfServers];
    
        for (int i = 0; i < this.numberOfServers; i++) {
            this.targets[i] = host + ":" + (port + i);
			System.out.printf("targets[%d] = %s%n", i, this.targets[i]);
		}
    }

	public void setupCommunications() {
		this.channels = new ManagedChannel[numberOfServers];

		for (int i = 0; i < numberOfServers; i++) {
			this.channels[i] = ManagedChannelBuilder.forTarget(targets[i]).usePlaintext().build();
		}

		this.asyncStubs = new DidaMeetingsMainServiceGrpc.DidaMeetingsMainServiceStub[numberOfServers];

		for (int i = 0; i < numberOfServers; i++) {
			this.asyncStubs[i] = DidaMeetingsMainServiceGrpc.newStub(channels[i]);
		}
	}

	public void terminateComms() {
		for (int i = 0; i < numberOfServers; i++) {
			this.channels[i].shutdownNow();
		}
	}

	public DidaMeetingsMainServiceGrpc.DidaMeetingsMainServiceStub[] getAsyncStubs() {
		return asyncStubs;
	}
}