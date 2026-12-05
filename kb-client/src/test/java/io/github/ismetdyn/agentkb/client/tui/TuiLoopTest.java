package io.github.ismetdyn.agentkb.client.tui;

import static io.github.ismetdyn.agentkb.client.tui.TuiSamples.key;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.ismetdyn.agentkb.client.tui.Mode.Screen;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * How TuiLoop turns a call's end into what TuiState hears: an Error is told as a failure (a job
 * never stays running) and then thrown on, never swallowed.
 */
class TuiLoopTest {

    @Test
    void an_error_ends_the_job_as_failed_and_is_thrown_on() {
        TuiState state = ReviewSamples.on(Screen.MAINTENANCE);
        state.onKey(key('3'));
        state.jobStarted(Jobs.Job.CHECK);
        assertThat(state.jobs.isRunning(Jobs.Job.CHECK)).isTrue();
        List<Supplier<List<Intent>>> told = new ArrayList<>();

        assertThatThrownBy(
                        () ->
                                TuiLoop.answer(
                                        state,
                                        new Intent.Check(),
                                        intent -> {
                                            throw new OutOfMemoryError("kbtest");
                                        },
                                        told::add))
                .isInstanceOf(OutOfMemoryError.class);

        assertThat(told).hasSize(1);
        told.get(0).get();
        assertThat(state.jobs.isRunning(Jobs.Job.CHECK)).isFalse();
        assertThat(state.jobs.hasFailed(Jobs.Job.CHECK)).isTrue();
        assertThat(state.mode.message())
                .isEqualTo("check: unexpected failure (java.lang.OutOfMemoryError)");
    }

    @Test
    void a_runtime_failure_is_told_by_its_class_only() {
        TuiState state = ReviewSamples.on(Screen.MAINTENANCE);
        state.onKey(key('4'));
        List<Supplier<List<Intent>>> told = new ArrayList<>();

        TuiLoop.answer(
                state,
                new Intent.Doctor(),
                intent -> {
                    throw new IllegalStateException("value kbtest-secret");
                },
                told::add);
        told.get(0).get();

        assertThat(state.mode.message())
                .isEqualTo("doctor: unexpected failure (java.lang.IllegalStateException)");
    }
}
