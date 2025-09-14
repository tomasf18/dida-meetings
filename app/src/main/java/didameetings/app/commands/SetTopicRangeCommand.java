package didameetings.app.commands;

import didameetings.app.domain.ClientContext;
import didameetings.util.Command;

public class SetTopicRangeCommand implements Command<ClientContext> {
    @Override
    public String id() {
        return "trange";
    }

    @Override
    public void execute(ClientContext ctx, String[] args) {
        try {
            if (args.length < 2) {
                throw new IllegalArgumentException("Must specify topic range");
            }
            ctx.setTopicRange(Integer.parseInt(args[0]));
        } catch (NumberFormatException e) {
            throw new NumberFormatException("Invalid number of meetings specified");
        }
    }
}