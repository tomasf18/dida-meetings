package didameetings.util;

import io.grpc.StatusRuntimeException;

import java.util.List;
import java.util.Scanner;

public class CommandProcessor<Ctx> {
  private final CommandRegistry<Ctx> commandRegistry = new CommandRegistry<>();
  private final String appName;

  public CommandProcessor(List<Command<Ctx>> commands, String appName) {
    commands.forEach(commandRegistry::register);
    this.appName = appName;
  }

  public void parseInteractiveCommands(Ctx ctx) {
    Scanner scanner = new Scanner(System.in);

    while (true) {
      System.out.printf("%s> ", appName);
      String command = scanner.nextLine().trim();
      String[] args = command.split(" ");

      if (args[0].equals("exit")) {
        scanner.close();
        return;
      }

      Command<Ctx> nextCmd = commandRegistry.get(args[0]);
      if (nextCmd == null) {
        System.out.println("Unknown command: " + args[0]);
        continue;
      }

      try {
        nextCmd.execute(ctx, args);
      } catch (IllegalArgumentException e) {
        System.out.println(args[0] + ": " + e.getMessage());
        nextCmd.printUsage();
      } catch (StatusRuntimeException e) {
        System.out.println("Remote Call Error: " + e.getStatus().getDescription());
      }
    }
  }

  public CommandRegistry<Ctx> getCommandRegistry() {
    return commandRegistry;
  }
}