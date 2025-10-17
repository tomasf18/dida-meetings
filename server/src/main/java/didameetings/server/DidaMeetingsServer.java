package didameetings.server;

import didameetings.server.state.LeaderLoop;
import io.grpc.BindableService;
import io.grpc.ServerBuilder;
import io.grpc.Server;
import didameetings.configs.ConfigurationScheduler;
import didameetings.configs.Schedule;
import didameetings.server.application.GrpcServerManagement;
import didameetings.server.grpc.*;
import didameetings.server.state.DebugMode;
import didameetings.server.state.ServerContext;

public class DidaMeetingsServer {

    static ServerContext serverContext;

    public static void main(String[] args) throws Exception {
        System.out.println("\n[DidaMeetingsServer main()] Starting main()");
        System.out.println("[DidaMeetingsServer main()] Class: " + DidaMeetingsServer.class.getSimpleName());
        System.out.println("[DidaMeetingsServer main()] Received " + args.length + " arguments:");
        for (int i = 0; i < args.length; i++) {
            System.out.println("  arg[" + i + "] = " + args[i]);
        }

        // Check arguments.
        if (args.length < 4) {
            System.err.println("[DidaMeetingsServer main()] Argument(s) missing!");
            System.err.println("[DidaMeetingsServer main()] Usage: java " + DidaMeetingsServer.class.getName()
                    + " baseport replica-id scheduler max_participants");
            return;
        }

        int basePort = Integer.parseInt(args[0]);
        int replicaId = Integer.parseInt(args[1]);
        char scheduler = args[2].charAt(0);
        Schedule schedule = ConfigurationScheduler.createSchedule(scheduler);

        if (schedule == null) {
            System.err.println("[DidaMeetingsServer main()] Invalid schedule!");
            System.exit(1);
        }

        int max = Integer.parseInt(args[3]);

        DebugMode debugMode = new DebugMode();
        
        GrpcServerManagement communicator = new GrpcServerManagement(
                        schedule.allParticipants(), basePort);

        serverContext = new ServerContext(replicaId, schedule, max, debugMode, communicator);

        LeaderLoop leaderLoop = new LeaderLoop(serverContext, debugMode);
        Thread leaderLoopHandle = new Thread(leaderLoop);

        // Start main loop thread and save handle for terminating it later
        System.out.println("[DidaMeetingsServer] Starting main loop thread...");
        leaderLoopHandle.start();
        serverContext.setMainLoopHandle(leaderLoopHandle);

        // Server host port.
        int port = basePort + replicaId;
        System.out.println("[DidaMeetingsServer] Server will listen on port " + port);

        final BindableService service_impl = new GrpcMainService(serverContext);
        final BindableService master_impl = new GrpcMasterService(serverContext, leaderLoop);
        final BindableService paxos_impl = new GrpcPaxosService(serverContext);
        final BindableService topic_impl = new GrpcTopicService(serverContext);

        // Create a new server to listen on port.
        Server server = ServerBuilder.forPort(port).addService(service_impl).addService(master_impl)
                .addService(paxos_impl).addService(topic_impl).build();
        server.start();
        System.out.println("\n[DidaMeetingsServer] Server started and listening on port " + port);

        // Add shutdown hook to gracefully stop the server
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("[DidaMeetingsServer] Shutdown signal received. Stopping server...");
            server.shutdown();
            try {
                server.awaitTermination();
            } catch (InterruptedException e) {
                System.err.println("[DidaMeetingsServer] Server termination interrupted: " + e.getMessage());
            }
            // Gracefully close the Leader Loop Thread
            if (leaderLoopHandle.isAlive()) {
                System.out.println("[DidaMeetingsServer] Stopping main-loop thread...");
                leaderLoopHandle.interrupt();
            }
            // Shutdown server context components
            System.out.println("[DidaMeetingsServer] Shutting down FastTopicManager...");
            serverContext.shutdown();
            System.out.println("[DidaMeetingsServer] Server stopped.");
        }));

        // Do not exit the main thread. Wait until server is terminated.
        System.out.println("[DidaMeetingsServer] Main thread waiting for server termination...");
        server.awaitTermination();
    }
}
