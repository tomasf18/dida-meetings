package didameetings.util;

public interface Command<Ctx> {
  String id();

  void execute(Ctx ctx, String[] args);

  void printUsage();
}
