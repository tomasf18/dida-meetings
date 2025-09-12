package didameetings.configs;

public class ConfigurationScheduler {
  public static Schedule createSchedule(char option) {
    return switch (option) {
      case 'A' -> new ScheduleA();
      case 'B' -> new ScheduleB();
      default -> null;
    };
  }
}
