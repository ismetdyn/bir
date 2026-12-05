package io.github.ismetdyn.agentkb.client.tui;

import io.github.ismetdyn.agentkb.api.CheckAnswer;
import io.github.ismetdyn.agentkb.api.DoctorAnswer;
import io.github.ismetdyn.agentkb.api.ScanAnswer;
import io.github.ismetdyn.agentkb.api.SyncAnswer;
import io.github.ismetdyn.agentkb.client.MaintenanceApi;
import java.util.List;
import java.util.function.Supplier;

/**
 * The REST call of a slow Intent, made on TuiLoop's own thread for them; it returns what to tell
 * TuiState on the render thread. The summaries read as kb's own output.
 */
final class JobCalls {

    private JobCalls() {}

    /**
     * @throws io.github.ismetdyn.agentkb.client.KbException if the server refuses or cannot be
     *     reached, or a file to add cannot be read; TuiLoop hands it to TuiState
     */
    static Supplier<List<Intent>> request(MaintenanceApi api, TuiState state, Intent.Slow intent) {
        return switch (intent) {
            case Intent.AddDocument add -> {
                MaintenanceApi.AddedDocument added =
                        api.addDocument(add.file(), add.name(), add.about());
                yield () -> state.documentAdded(add, added);
            }
            case Intent.Scan scan -> {
                ScanAnswer answer = api.scan(scan.path());
                yield done(
                        state,
                        Jobs.Job.SCAN,
                        ToolLines.scan(answer),
                        "scanned "
                                + answer.project()
                                + ": "
                                + answer.files()
                                + " files; batch "
                                + answer.batch());
            }
            case Intent.Sync sync -> {
                SyncAnswer answer = api.sync();
                List<EntityLines.Line> lines = ToolLines.sync(answer);
                yield done(state, Jobs.Job.SYNC, lines, "sync: " + lines.get(0).text());
            }
            case Intent.Check check -> {
                CheckAnswer answer = api.check();
                List<EntityLines.Line> lines = ToolLines.check(answer);
                yield done(state, Jobs.Job.CHECK, lines, "check: " + lines.getLast().text());
            }
            case Intent.Doctor doctor -> {
                DoctorAnswer answer = api.doctor();
                long failed = answer.checks().stream().filter(c -> !c.ok()).count();
                yield done(
                        state,
                        Jobs.Job.DOCTOR,
                        ToolLines.doctor(answer),
                        "doctor: " + (failed == 0 ? "every check passed" : failed + " failed"));
            }
        };
    }

    private static Supplier<List<Intent>> done(
            TuiState state, Jobs.Job job, List<EntityLines.Line> lines, String summary) {
        return () -> {
            state.jobDone(job, lines, summary);
            return List.of();
        };
    }
}
