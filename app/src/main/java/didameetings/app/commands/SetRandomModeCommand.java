package didameetings.app.commands;

import didameetings.app.domain.ClientContext;
import didameetings.util.Command;

public class SetRandomModeCommand implements Command<ClientContext> {
    @Override
    public String id() {
        return "random-mode";
    }

    @Override
    public void execute(ClientContext ctx, String[] args) {
        ctx.setInteractiveMode(false);
    }
}