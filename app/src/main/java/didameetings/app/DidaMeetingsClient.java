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
        new TopicCommand()
    ), "Client");
    ClientContext context = new ClientContext(args);

    context.setup(commandProcessor);

    if (context.getInteractiveMode()) {
      commandProcessor.parseInteractiveCommands(context);
    } else {
      // do random mode
    }

    context.terminate();
  }
}
