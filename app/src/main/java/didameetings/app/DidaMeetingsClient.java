package didameetings.app;

import didameetings.app.commands.*;
import didameetings.app.domain.ClientContext;
import didameetings.util.CommandProcessor;

import java.util.List;

public class DidaMeetingsClient {

  public static void main(String[] args) {
    CommandProcessor<ClientContext> commandProcessor = new CommandProcessor<>(List.of(
        new HelpCommand(),
        new SetMeetingRangeCommand(),
        new SetParticipantRangeCommand(),
        new SetTopicRangeCommand(),
        new SetRandomModeCommand(),
        new OpenCommand(),
        new CloseCommand(),
        new AddCommand(),
        new TopicCommand(),
        new ShowCommand(),
        new LoopCommand()), "Client");
    ClientContext context = new ClientContext();

    System.out.println(DidaMeetingsClient.class.getSimpleName());

    try {
      context.setup(args, commandProcessor);
    } catch (IllegalArgumentException e) {
      System.err.println(e.getMessage());
      context.getAppConfig().printUsage();
      System.exit(1);
    }

    if (context.isInteractiveMode()) {
      commandProcessor.parseInteractiveCommands(context);
    } else {
      LoopCommand loopCommand = new LoopCommand();
      String[] loopArgs = {"loop", String.valueOf(context.getAppConfig().getNumIterations())};
      loopCommand.execute(context, loopArgs);
    }

    context.terminate();
  }
}