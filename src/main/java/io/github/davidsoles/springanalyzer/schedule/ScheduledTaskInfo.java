package io.github.davidsoles.springanalyzer.schedule;

/**
 * A method scheduled by Spring's {@code @Scheduled} support.
 *
 * @param handler      Class#method that runs on a schedule
 * @param classFqn     fully qualified name of the concrete bean class
 * @param methodName   method name
 * @param declaredIn   type where the scheduling annotation is declared
 * @param annotation   annotation used at the method: Scheduled, Schedules, or a composed name
 * @param scheduleType cron | fixed-rate | fixed-delay | unknown
 * @param cron         cron expression, or an empty string
 * @param fixedRate    fixed rate value, or an empty string
 * @param fixedDelay   fixed delay value, or an empty string
 * @param initialDelay initial delay value, or an empty string
 * @param zone         cron zone, or an empty string
 * @param timeUnit     time unit name, or an empty string when Spring's default applies
 * @param file         source file containing the annotation
 * @param line         line of the scheduling annotation
 * @param methodLine   line where the method starts
 */
public record ScheduledTaskInfo(
        String handler,
        String classFqn,
        String methodName,
        String declaredIn,
        String annotation,
        String scheduleType,
        String cron,
        String fixedRate,
        String fixedDelay,
        String initialDelay,
        String zone,
        String timeUnit,
        String file,
        int line,
        int methodLine) {
}
