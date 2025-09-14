package didameetings.app;

import didameetings.DidaMeetingsMainServiceGrpc;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;

public class GrpcClientManager {
    private String[] targets;
    private ManagedChannel[] channels;
    private DidaMeetingsMainServiceGrpc.DidaMeetingsMainServiceStub[] asyncStubs;
    private int serverCount;

    public GrpcClientManager(String host, int port, int serverCount) { 
        this.serverCount = serverCount;
        this.targets = new String[serverCount];
    
        for (int i = 0; i < this.serverCount; i++) {
            this.targets[i] = host + ":" + (port + i);
			System.out.printf("targets[%d] = %s%n", i, this.targets[i]);
		}
    }

	public void initComms() {
		this.channels = new ManagedChannel[serverCount];

		for (int i = 0; i < serverCount; i++) {
			this.channels[i] = ManagedChannelBuilder.forTarget(targets[i]).usePlaintext().build();
		}

		this.asyncStubs = new DidaMeetingsMainServiceGrpc.DidaMeetingsMainServiceStub[serverCount];

		for (int i = 0; i < serverCount; i++) {
			this.asyncStubs[i] = DidaMeetingsMainServiceGrpc.newStub(channels[i]);
		}
	}

	public void terminateComms() {
		for (int i = 0; i < serverCount; i++) {
			this.channels[i].shutdownNow();
		}
	}

	public DidaMeetingsMainServiceGrpc.DidaMeetingsMainServiceStub[] getAsyncStubs() {
		return asyncStubs;
	}
}