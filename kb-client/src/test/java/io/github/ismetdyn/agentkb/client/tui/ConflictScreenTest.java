package io.github.ismetdyn.agentkb.client.tui;

import static io.github.ismetdyn.agentkb.client.tui.ReviewSamples.CONFLICT;
import static io.github.ismetdyn.agentkb.client.tui.ReviewSamples.CONFLICTS;
import static io.github.ismetdyn.agentkb.client.tui.ReviewSamples.conflicts;
import static io.github.ismetdyn.agentkb.client.tui.ReviewSamples.load;
import static io.github.ismetdyn.agentkb.client.tui.TuiSamples.APP;
import static io.github.ismetdyn.agentkb.client.tui.TuiSamples.entity;
import static io.github.ismetdyn.agentkb.client.tui.TuiSamples.key;
import static io.github.ismetdyn.agentkb.client.tui.TuiSamples.loadList;
import static io.github.ismetdyn.agentkb.client.tui.TuiSamples.ready;
import static org.assertj.core.api.Assertions.assertThat;

import dev.tamboui.tui.event.KeyCode;
import io.github.ismetdyn.agentkb.client.tui.Mode.Focus;
import io.github.ismetdyn.agentkb.client.tui.Mode.Screen;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The conflicts screen (plan.md H8b, tui-gui-references §1.5–1.6): the waiting value next to the
 * current one with source and date; accept-new and keep-old only behind a question that starts on
 * Cancel; an answer the screen no longer waits for is dropped.
 */
class ConflictScreenTest {

    @Test
    void c_opens_the_conflicts_and_the_detail_follows_the_conflicts_record() {
        TuiState state = ready();

        Intent.LoadReview load = load(state.onKey(key('c')));

        assertThat(load).isEqualTo(new Intent.LoadReview(Screen.CONFLICTS, load.seq(), null, null));
        assertThat(state.mode.screen()).isEqualTo(Screen.CONFLICTS);
        assertThat(state.mode.focus()).isEqualTo(Focus.LIST);
        state.detail.forget();
        assertThat(
                        state.review.loaded(
                                state.review.conflicts, load.seq(), CONFLICTS.conflicts(), 0))
                .containsExactly(new Intent.Open(APP));
        assertThat(state.review.conflicts.selected()).isEqualTo(CONFLICTS.conflicts().get(0));
    }

    @Test
    void an_older_list_answer_is_dropped_and_its_failure_is_silent() {
        TuiState state = ready();
        long older = load(state.onKey(key('c'))).seq();
        long newer = load(state.onKey(key('c'))).seq();

        assertThat(state.review.loaded(state.review.conflicts, older, CONFLICTS.conflicts(), 0))
                .isEmpty();
        assertThat(state.review.conflicts.items()).isEmpty();
        state.failed(new Intent.LoadReview(Screen.CONFLICTS, older, null, null), "boom", false);
        assertThat(state.mode.message()).isNull();

        state.review.loaded(state.review.conflicts, newer, CONFLICTS.conflicts(), 0);
        assertThat(state.review.conflicts.items()).hasSize(1);
    }

    /** Side by side: the current value with its fact's source and day, the pending one marked. */
    @Test
    void the_two_columns_carry_source_and_day() {
        var conflict = CONFLICTS.conflicts().get(0);

        assertThat(ReviewLines.current(conflict, entity(APP, "current")))
                .extracting(EntityLines.Line::text)
                .containsExactly("ornek-app-01  ip @prod", "192.0.2.21", "  user 2026-05-10");
        assertThat(ReviewLines.current(conflict, null))
                .extracting(EntityLines.Line::text)
                .containsExactly("ornek-app-01  ip @prod", "192.0.2.21");
        assertThat(ReviewLines.pending(conflict))
                .extracting(EntityLines.Line::text)
                .containsExactly("ornek-app-01  ip @prod", "192.0.2.25", "  agent 2026-10-28");
        assertThat(ReviewLines.pending(conflict).get(1).alert()).isTrue();
    }

    @Test
    void accept_new_asks_first_and_enter_alone_cancels() {
        TuiState state = conflicts();

        assertThat(state.onKey(key('n'))).isEmpty();
        assertThat(state.mode.focus()).isEqualTo(Focus.CONFIRM);
        assertThat(state.forms.question().chosen()).isFalse();
        assertThat(state.onKey(key(KeyCode.ENTER))).isEmpty();
        assertThat(state.mode.focus()).isEqualTo(Focus.LIST);

        state.onKey(key('n'));
        state.onKey(key(KeyCode.RIGHT));
        assertThat(state.onKey(key(KeyCode.ENTER)))
                .containsExactly(new Intent.Resolve(CONFLICT, "accept-new"));
    }

    /** CWE-367: the answer resolves the conflict the question named, whatever the list did. */
    @Test
    void keep_old_resolves_the_conflict_it_asked_about_after_the_list_moved() {
        TuiState state = conflicts();
        state.onKey(key('o'));
        long reload = load(state.written(new Intent.Accept("P1"), "B0", 0)).seq();
        state.review.loaded(state.review.conflicts, reload, List.of(), 0);

        state.onKey(key('y'));

        assertThat(state.onKey(key(KeyCode.ENTER)))
                .containsExactly(new Intent.Resolve(CONFLICT, "keep-old"));
    }

    @Test
    void resolving_needs_a_conflict_and_record_commands_wait_for_the_records_screen() {
        TuiState state = ready();
        load(state.onKey(key('c')));

        assertThat(state.onKey(key('n'))).isEmpty();
        assertThat(state.mode.message()).isEqualTo("accept-new: no conflict selected");
        assertThat(state.onKey(key('e'))).isEmpty();
        assertThat(state.mode.message()).isEqualTo("edit: only on the records screen (Esc)");
    }

    @Test
    void escape_goes_back_to_the_records_and_reloads_them() {
        TuiState state = conflicts();

        List<Intent> back = state.onKey(key(KeyCode.ESCAPE));

        assertThat(state.mode.screen()).isEqualTo(Screen.RECORDS);
        assertThat(loadList(back).query()).isEmpty();
    }
}
