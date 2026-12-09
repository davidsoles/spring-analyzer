package io.github.davidsoles.springanalyzer.schedule;

import java.util.List;

/**
 * Scheduling analysis result.
 *
 * @param enabled whether {@code @EnableScheduling} was found in the repository
 * @param tasks   scheduled tasks found
 */
public record SchedulingInfo(boolean enabled, List<ScheduledTaskInfo> tasks) {

    public SchedulingInfo {
        tasks = List.copyOf(tasks);
    }

    public int taskCount() {
        return tasks.size();
    }

    public int classCount() {
        return (int) tasks.stream()
                .map(ScheduledTaskInfo::classFqn)
                .distinct()
                .count();
    }
}
