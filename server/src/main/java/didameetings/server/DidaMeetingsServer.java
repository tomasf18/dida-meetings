package didameetings.server;

import io.grpc.BindableService;
import io.grpc.ServerBuilder;
import io.grpc.Server;
import didameetings.server.grpc.*;
import didameetings.server.state.ServerState;
import didameetings.server.transport.ClusterCommunicator;
import didameetings.server.state.MainLoop;

public class DidaMeetingsServer {

    /*
     * Server state.
     * Static means that there is only one instance of this variable for all objects
     * of this class.
     * This is, all objects share the same variable.
     */
    static ServerState serverState;

    /**
     * Server host port.
     */
    private static int port;

    public static void main(String[] args) throws Exception {

        System.out.println(DidaMeetingsServer.class.getSimpleName());

        // Print received arguments.
        System.out.printf("Received %d arguments%n", args.length);
        for (int i = 0; i < args.length; i++) {
            System.out.printf("arg[%d] = %s%n", i, args[i]);
        }

        // Check arguments.
        if (args.length < 4) {
            System.err.println("Argument(s) missing!");
            System.err.printf("Usage: java %s baseport replica-id scheduler max_participants\n",
                    DidaMeetingsServer.class.getName());
            return;
        }

        int basePort = Integer.parseInt(args[0]);
        int replicaId = Integer.parseInt(args[1]);
        char scheduler = args[2].charAt(0);
        int max = Integer.parseInt(args[3]);

        serverState = new ServerState(replicaId, scheduler, max);

        ClusterCommunicator communicator = new ClusterCommunicator(
                serverState.getSchedule().allParticipants(), basePort);

        MainLoop mainLoop = new MainLoop(serverState, communicator);
        new Thread(mainLoop, "main-loop").start();

        port = basePort + replicaId;

        final BindableService service_impl = new GrpcMainService(serverState, mainLoop);
        final BindableService master_impl = new GrpcMasterService(serverState, mainLoop);
        final BindableService paxos_impl = new GrpcPaxosService(serverState, mainLoop, communicator);

        // Create a new server to listen on port.
        Server server = ServerBuilder.forPort(port).addService(service_impl).addService(master_impl)
                .addService(paxos_impl).build();
        // Start the server.
        server.start();
        // Server threads are running in the background.
        System.out.println("Server started");

        // Add shutdown hook to gracefully stop the server
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("Shutdown signal received. Stopping server...");
            if (server != null) {
                server.shutdown();
                try {
                    server.awaitTermination();
                } catch (InterruptedException e) {
                    System.err.println("Server termination interrupted: " + e.getMessage());
                }
            }
            System.out.println("Server stopped.");
        }));

        // Do not exit the main thread. Wait until server is terminated.
        server.awaitTermination();
    }
}
