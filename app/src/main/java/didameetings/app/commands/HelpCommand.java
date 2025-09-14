package didameetings.app.commands;

import didameetings.app.domain.ClientContext;
import didameetings.util.Command;

public class HelpCommand implements Command<ClientContext> {
    public boolean interactive = false;

    @Override
    public String id() {
        return "help";
    }

    @Override
    public void execute(ClientContext ctx, String[] args) {
        if (interactive) {
            System.out.println("""
                    \thelp
                    \topen <meeting_id>
                    \tclose <meeting_id>
                    \tadd <meeting_id> <participant_id>
                    \ttopic <meeting_id> <participant_id> <topic_id>
                    \tshow
                    \tloop
                    \tmrange <meeting_range>
                    \tprange <participant_range>
                    \ttrange <topic_range>
                    \tsleep <sleep_range>
                    \texit
                    """);
        } else {
            System.out.println("""
                    \t--help
                    \t--mrange=<meeting_range>
                    \t--prange=<participant_range>
                    \t--trange=<topic_range>
                    \t--random-mode=<iterations>
                    """);
        }
    }
}