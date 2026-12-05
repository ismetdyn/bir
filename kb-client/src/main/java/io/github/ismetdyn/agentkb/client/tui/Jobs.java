package io.github.ismetdyn.agentkb.client.tui;

import io.github.ismetdyn.agentkb.client.tui.EntityLines.Line;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * The maintenance screen's jobs (plan.md H8d): which one waits, which one runs and the output of
 * each one's last run, its answer or the server's refusal. TuiLoop runs them one after another on
 * their own thread, so a list asked for meanwhile still comes; a job sent behind another waits, and
 * one job is sent at most once at a time.
 */
final class Jobs {

    /** The jobs in the screen's order; {@code key} starts it there. */
    enum Job {
        SCAN("scan", "1"),
        SYNC("sync", "2"),
        CHECK("check", "3"),
        DOCTOR("doctor", "4");

        private final String id;
        private final String key;

        Job(String id, String key) {
            this.id = id;
            this.key = key;
        }

        String id() {
            return id;
        }

        String key() {
            return key;
        }

        /** The job a call is, null for any other call. */
        static @Nullable Job of(Intent intent) {
            return switch (intent) {
                case Intent.Scan scan -> SCAN;
                case Intent.Sync sync -> SYNC;
                case Intent.Check check -> CHECK;
                case Intent.Doctor doctor -> DOCTOR;
                default -> null;
            };
        }
    }

    private final Set<Job> waiting = EnumSet.noneOf(Job.class);
    private final Set<Job> running = EnumSet.noneOf(Job.class);
    private final Set<Job> failed = EnumSet.noneOf(Job.class);
    private final Map<Job, List<Line>> output = new EnumMap<>(Job.class);

    /** Sent, but behind another slow call on TuiLoop's thread for them. */
    boolean isWaiting(Job job) {
        return waiting.contains(job);
    }

    boolean isRunning(Job job) {
        return running.contains(job);
    }

    /** Whether the last run ended with a refusal or no answer. */
    boolean hasFailed(Job job) {
        return failed.contains(job);
    }

    boolean hasRun(Job job) {
        return output.containsKey(job);
    }

    /** The last run's output, empty if none ended yet. */
    List<Line> output(Job job) {
        return output.getOrDefault(job, List.of());
    }

    /** The key sent it; it waits until TuiLoop's thread takes it up. */
    void send(Job job) {
        waiting.add(job);
    }

    /** TuiLoop's thread took it up: its call is out. */
    void start(Job job) {
        waiting.remove(job);
        running.add(job);
    }

    void done(Job job, List<Line> lines) {
        end(job);
        failed.remove(job);
        output.put(job, List.copyOf(lines));
    }

    void fail(Job job, String failure) {
        end(job);
        failed.add(job);
        output.put(job, List.of(new Line(failure, false, true)));
    }

    /** Why {@code job} cannot be sent now, null if it can. */
    @Nullable String blocked(Job job) {
        if (isWaiting(job)) {
            return "waiting already";
        }
        return isRunning(job) ? "running already" : null;
    }

    private void end(Job job) {
        waiting.remove(job);
        running.remove(job);
    }
}
