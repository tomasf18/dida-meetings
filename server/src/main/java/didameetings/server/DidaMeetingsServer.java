package didameetings.server;

import io.grpc.BindableService;
import io.grpc.ServerBuilder;
import io.grpc.Server;
import didameetings.server.application.GrpcServerManagement;
import didameetings.server.grpc.*;
import didameetings.server.state.DebugMode;
import didameetings.server.state.MainLoop;
import didameetings.server.state.ServerContext;

public class DidaMeetingsServer {

    /*
     * Server state.
     * Static means that there is only one instance of this variable for all objects
     * of this class.
     * This is, all objects share the same variable.
     */
    static ServerContext serverContext;

    public static void main(String[] args) throws Exception {

        System.out.println("\n[DidaMeetingsServer] Starting main()");
        System.out.println("[DidaMeetingsServer] Class: " + DidaMeetingsServer.class.getSimpleName());
        System.out.println("[DidaMeetingsServer] Received " + args.length + " arguments:");
        for (int i = 0; i < args.length; i++) {
            System.out.println("  arg[" + i + "] = " + args[i]);
        }

        // Check arguments.
        if (args.length < 4) {
            System.err.println("[DidaMeetingsServer] Argument(s) missing!");
            System.err.println("[DidaMeetingsServer] Usage: java " + DidaMeetingsServer.class.getName()
                    + " baseport replica-id scheduler max_participants");
            return;
        }

        int basePort = Integer.parseInt(args[0]);
        int replicaId = Integer.parseInt(args[1]);
        char scheduler = args[2].charAt(0);
        int max = Integer.parseInt(args[3]);

        DebugMode debugMode = new DebugMode();

        serverContext = new ServerContext(replicaId, scheduler, max, debugMode);

        GrpcServerManagement communicator = new GrpcServerManagement(
                serverContext.getSchedule().allParticipants(), basePort);

        MainLoop mainLoop = new MainLoop(serverContext, communicator, debugMode);
        Thread mainLoopHandle = new Thread(mainLoop);

        // Start main loop thread and save handle for terminating it later
        System.out.println("[DidaMeetingsServer] Starting main loop thread...");
        mainLoopHandle.start();
        serverContext.setMainLoopHandle(mainLoopHandle);

        // Server host port.
        int port = basePort + replicaId;
        System.out.println("[DidaMeetingsServer] Server will listen on port " + port);

        final BindableService service_impl = new GrpcMainService(serverContext, mainLoop);
        final BindableService master_impl = new GrpcMasterService(serverContext, mainLoop);
        final BindableService paxos_impl = new GrpcPaxosService(serverContext, mainLoop, communicator);

        // Create a new server to listen on port.
        Server server = ServerBuilder.forPort(port).addService(service_impl).addService(master_impl)
                .addService(paxos_impl).build();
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
            // Gracefully close the Main Loop Thread
            if (mainLoopHandle.isAlive()) {
                System.out.println("[DidaMeetingsServer] Stopping main-loop thread...");
                mainLoopHandle.interrupt();
            }
            System.out.println("[DidaMeetingsServer] Server stopped.");
        }));

        // Do not exit the main thread. Wait until server is terminated.
        System.out.println("[DidaMeetingsServer] Main thread waiting for server termination...");
        server.awaitTermination();
    }
}
