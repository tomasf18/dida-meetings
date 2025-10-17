package didameetings.configs;

public class ConfigurationScheduler {
  private ConfigurationScheduler() {
    // Prevent instantiation
  }

  public static Schedule createSchedule(char option) {
    return switch (option) {
      case 'A' -> new ScheduleA();
      case 'B' -> new ScheduleB();
      case 'C' -> new ScheduleC();
      default -> null;
    };
  }
}