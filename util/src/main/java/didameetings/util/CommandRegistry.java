package didameetings.util;

import java.util.HashMap;
import java.util.Map;

public class CommandRegistry<C> {
  private final Map<String, Command<C>> commands = new HashMap<>();

  public void register(Command<C> cmd) {
    commands.put(cmd.id(), cmd);
  }

  public Command<C> get(String name) {
    return commands.get(name);
  }
}
