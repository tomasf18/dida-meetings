package didameetings.server;

import io.grpc.BindableService;
import io.grpc.Server;
import io.grpc.ServerBuilder;

public class DidaMeetingsServer {

  /*
   * Server state.
   * Static means that there is only one instance of this variable for all objects of this class.
   * This is, all objects share the same variable.
   */
  static DidaMeetingsServerState server_state;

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
      System.err.printf("Usage: java %s baseport replica-id scheduler max_participants\n", Server.class.getName());
      return;
    }

    int base_port = Integer.parseInt(args[0]);
    int my_id = Integer.parseInt(args[1]);
    char scheduler = args[2].charAt(0);
    int max = Integer.parseInt(args[3]);

    server_state = new DidaMeetingsServerState(base_port, my_id, scheduler, max);

    port = base_port + my_id;

    final BindableService service_impl = new DidaMeetingsMainServiceImpl(server_state);
    final BindableService master_impl = new DidaMeetingsMasterServiceImpl(server_state);
    final BindableService paxos_impl = new DidaMeetingsPaxosServiceImpl(server_state);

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
