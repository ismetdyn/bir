package io.github.ismetdyn.agentkb.client.tui;

import static io.github.ismetdyn.agentkb.client.tui.TuiSamples.key;
import static io.github.ismetdyn.agentkb.client.tui.TuiSamples.ready;
import static io.github.ismetdyn.agentkb.client.tui.TuiSamples.type;
import static org.assertj.core.api.Assertions.assertThat;

import dev.tamboui.tui.event.KeyCode;
import io.github.ismetdyn.agentkb.api.CheckAnswer;
import io.github.ismetdyn.agentkb.api.DoctorAnswer;
import io.github.ismetdyn.agentkb.api.ScanAnswer;
import io.github.ismetdyn.agentkb.api.SyncAnswer;
import io.github.ismetdyn.agentkb.client.tui.EntityLines.Line;
import io.github.ismetdyn.agentkb.client.tui.Mode.Focus;
import io.github.ismetdyn.agentkb.client.tui.Mode.Screen;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The maintenance screen of plan.md H8d: scan (1), sync (2), check (3) and doctor (4) start a long
 * call TuiLoop makes on its own thread; the job's row says it runs, a second start is refused, the
 * answer or the refusal becomes the job's output on the right.
 */
class MaintenanceScreenTest {

    @Test
    void m_shows_the_four_jobs_none_run_yet() {
        TuiState state = ready();

        assertThat(state.onKey(key('m'))).isEmpty();

        assertThat(state.mode.screen()).isEqualTo(Screen.MAINTENANCE);
        assertThat(state.review.jobs.items())
                .containsExactly(Jobs.Job.SCAN, Jobs.Job.SYNC, Jobs.Job.CHECK, Jobs.Job.DOCTOR);
        assertThat(ToolLines.row(state.review.jobs.items().get(0), state.jobs).text())
                .contains("scan")
                .contains("not run");
    }

    @Test
    void scan_asks_for_the_path_closes_the_form_and_runs() {
        TuiState state = ReviewSamples.on(Screen.MAINTENANCE);

        state.onKey(key('1'));
        assertThat(state.mode.focus()).isEqualTo(Focus.FORM);
        type(state, "/home/kbtest/proje");
        List<Intent> sent = state.onKey(key(KeyCode.ENTER));

        assertThat(sent).containsExactly(new Intent.Scan("/home/kbtest/proje"));
        assertThat(state.mode.focus()).isEqualTo(Focus.LIST);
        assertThat(state.jobs.isWaiting(Jobs.Job.SCAN)).isTrue();
        assertThat(state.mode.message()).isEqualTo("scan waiting…");
        assertThat(state.onKey(key('1'))).isEmpty();
        assertThat(state.mode.message()).isEqualTo("scan: waiting already");

        state.jobStarted(Jobs.Job.SCAN);

        assertThat(state.jobs.isRunning(Jobs.Job.SCAN)).isTrue();
        assertThat(state.jobs.isWaiting(Jobs.Job.SCAN)).isFalse();
        assertThat(state.mode.message()).isEqualTo("scan running…");
        assertThat(state.onKey(key('1'))).isEmpty();
        assertThat(state.mode.message()).isEqualTo("scan: running already");
    }

    /** One slow call at a time: a job sent while another runs waits, and says so. */
    @Test
    void a_job_behind_another_says_waiting_until_it_starts() {
        TuiState state = ReviewSamples.on(Screen.MAINTENANCE);
        state.onKey(key('3'));
        state.jobStarted(Jobs.Job.CHECK);
        state.onKey(key('4'));

        assertThat(ToolLines.row(Jobs.Job.CHECK, state.jobs).text()).isEqualTo("3 check  running…");
        assertThat(ToolLines.row(Jobs.Job.DOCTOR, state.jobs).text())
                .isEqualTo("4 doctor  waiting…");
        assertThat(ToolLines.output(state.jobs, Jobs.Job.DOCTOR))
                .extracting(Line::text)
                .containsExactly("waiting… it starts when the job before it ends");

        state.jobStarted(Jobs.Job.DOCTOR);
        assertThat(ToolLines.row(Jobs.Job.DOCTOR, state.jobs).text())
                .isEqualTo("4 doctor  running…");
    }

    @Test
    void a_scan_answer_is_the_jobs_output() {
        TuiState state = ReviewSamples.on(Screen.MAINTENANCE);
        state.onKey(key('1'));
        type(state, "proje");
        state.onKey(key(KeyCode.ENTER));

        state.jobDone(
                Jobs.Job.SCAN,
                ToolLines.scan(
                        new ScanAnswer(
                                "ornek-proje",
                                "/home/kbtest/proje",
                                "B7",
                                12,
                                List.of("ornek-app-02"),
                                3,
                                1,
                                0,
                                0,
                                List.of("kb:secret/ornek-proje/local/TOKEN"),
                                List.of(),
                                List.of())),
                "scan: ornek-proje, 12 files; batch B7");

        assertThat(state.jobs.isRunning(Jobs.Job.SCAN)).isFalse();
        assertThat(state.mode.message()).isEqualTo("scan: ornek-proje, 12 files; batch B7");
        assertThat(state.jobs.output(Jobs.Job.SCAN))
                .extracting(Line::text)
                .contains(
                        "new entities: ornek-app-02",
                        "facts: 3 added, 1 refreshed, 0 closed, 0 conflicts");
    }

    @Test
    void a_refused_job_shows_the_servers_words_in_red() {
        TuiState state = ReviewSamples.on(Screen.MAINTENANCE);
        state.onKey(key('3'));

        state.failed(new Intent.Check(), "the repository is not a git repository", false);

        assertThat(state.jobs.isRunning(Jobs.Job.CHECK)).isFalse();
        assertThat(state.mode.isError()).isTrue();
        assertThat(state.mode.message()).isEqualTo("check: the repository is not a git repository");
        assertThat(state.jobs.output(Jobs.Job.CHECK))
                .containsExactly(new Line("the repository is not a git repository", false, true));
    }

    @Test
    void sync_asks_first_and_check_and_doctor_run_at_once() {
        TuiState state = ReviewSamples.on(Screen.MAINTENANCE);

        assertThat(state.onKey(key('2'))).isEmpty();
        assertThat(state.mode.focus()).isEqualTo(Focus.CONFIRM);
        assertThat(state.jobs.isRunning(Jobs.Job.SYNC)).isFalse();
        state.onKey(key(KeyCode.RIGHT));
        assertThat(state.onKey(key(KeyCode.ENTER))).containsExactly(new Intent.Sync());
        assertThat(state.jobs.isWaiting(Jobs.Job.SYNC)).isTrue();

        assertThat(state.onKey(key('3'))).containsExactly(new Intent.Check());
        assertThat(state.onKey(key('4'))).containsExactly(new Intent.Doctor());
        assertThat(state.review.jobs.selected()).isEqualTo(Jobs.Job.DOCTOR);
    }

    @Test
    void the_answers_read_as_kb_prints_them() {
        assertThat(
                        ToolLines.sync(
                                        new SyncAnswer(
                                                "3f9a1c0e5b7d2468ace013579bdf2468ace01357",
                                                true,
                                                140,
                                                212,
                                                2))
                                .get(0)
                                .text())
                .startsWith("commit 3f9a1c0e5b7d2468ace013579bdf2468ace01357, pushed");
        assertThat(
                        ToolLines.check(
                                new CheckAnswer(
                                        false,
                                        List.of(
                                                new CheckAnswer.Problem(
                                                        "orphan-edge", "E1", "points to x")))))
                .extracting(Line::text)
                .containsExactly("orphan-edge E1: points to x", "1 problems");
        assertThat(
                        ToolLines.doctor(
                                new DoctorAnswer(
                                        false,
                                        List.of(
                                                new DoctorAnswer.Check("git", true, null),
                                                new DoctorAnswer.Check(
                                                        "git-lfs", false, "Install git-lfs.")))))
                .extracting(Line::text)
                .containsExactly("git  ok", "git-lfs  fail  Install git-lfs.");
    }
}
