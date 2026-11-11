package io.github.ismetdyn.agentkb.client.tui;

import static io.github.ismetdyn.agentkb.client.tui.ReviewSamples.ACTIVITY;
import static io.github.ismetdyn.agentkb.client.tui.ReviewSamples.NEWER;
import static io.github.ismetdyn.agentkb.client.tui.ReviewSamples.OLDER;
import static io.github.ismetdyn.agentkb.client.tui.ReviewSamples.activity;
import static io.github.ismetdyn.agentkb.client.tui.ReviewSamples.batch;
import static io.github.ismetdyn.agentkb.client.tui.ReviewSamples.load;
import static io.github.ismetdyn.agentkb.client.tui.TuiSamples.key;
import static io.github.ismetdyn.agentkb.client.tui.TuiSamples.type;
import static org.assertj.core.api.Assertions.assertThat;

import dev.tamboui.tui.event.KeyCode;
import io.github.ismetdyn.agentkb.api.RevertAnswer;
import io.github.ismetdyn.agentkb.client.tui.Mode.Focus;
import io.github.ismetdyn.agentkb.client.tui.Mode.Screen;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The activity screen (plan.md H8b, tui-gui-references §1.7, lazygit's reflog): the batches with a
 * source and since filter, one batch's changes, revert only when the server says it can, behind a
 * question that starts on Cancel and names the counts, and the result counts after.
 */
class ActivityScreenTest {

    @Test
    void the_selected_batch_is_asked_for_and_an_older_answer_is_dropped() {
        TuiState state = activity();
        assertThat(state.review.activity.isWanted(NEWER)).isTrue();

        assertThat(state.onKey(key('j'))).containsExactly(new Intent.OpenBatch(OLDER));
        state.review.batchLoaded(NEWER, batch(NEWER, true, List.of()));
        assertThat(state.review.activity.batch()).isNull();
        state.failed(new Intent.OpenBatch(NEWER), "gone", false);
        assertThat(state.mode.message()).isNull();

        state.review.batchLoaded(OLDER, batch(OLDER, true, List.of()));
        assertThat(state.review.activity.batch().batch()).isEqualTo(OLDER);
    }

    @Test
    void the_filter_form_sends_source_and_since_and_closes() {
        TuiState state = activity();
        state.onKey(key('f'));
        type(state, "agent");
        state.onKey(key(KeyCode.TAB));
        type(state, "2026-11-01T00:00:00Z");

        Intent.LoadReview load = load(state.onKey(key(KeyCode.ENTER)));

        assertThat(load)
                .isEqualTo(
                        new Intent.LoadReview(
                                Screen.ACTIVITY, load.seq(), "agent", "2026-11-01T00:00:00Z"));
        assertThat(state.forms.form()).isNull();
        assertThat(state.mode.focus()).isEqualTo(Focus.LIST);
        assertThat(load(state.onKey(key('l'))).source()).isEqualTo("agent");
    }

    @Test
    void a_blocked_batch_names_the_batches_to_revert_first() {
        TuiState state = activity();
        state.review.batchLoaded(NEWER, batch(NEWER, false, List.of("B3", "B4")));

        assertThat(state.onKey(key('z'))).isEmpty();
        assertThat(state.mode.message())
                .isEqualTo(
                        "revert: the server says this batch cannot be reverted; revert these"
                                + " later batches first: B3, B4");
        assertThat(BatchLines.batch(state.review.activity.batch()))
                .extracting(EntityLines.Line::text)
                .contains(
                        "blocked: the server says this batch cannot be reverted; revert these"
                                + " later batches first: B3, B4");
    }

    /** The client infers no cause: a refusal without blockedBy is the server's word alone. */
    @Test
    void a_batch_the_server_will_not_revert_says_only_that() {
        TuiState state = activity();
        state.review.batchLoaded(NEWER, batch(NEWER, false, List.of()));

        state.onKey(key('z'));

        assertThat(state.mode.message())
                .isEqualTo("revert: the server says this batch cannot be reverted");
    }

    @Test
    void revert_asks_with_the_counts_and_enter_alone_cancels() {
        TuiState state = activity();
        assertThat(state.onKey(key('z'))).isEmpty();
        assertThat(state.mode.message()).isEqualTo("revert: the batch is still loading");
        state.review.batchLoaded(NEWER, batch(NEWER, true, List.of()));

        state.onKey(key('z'));
        assertThat(state.forms.question().lines()).anyMatch(line -> line.contains("12 opened"));
        assertThat(state.onKey(key(KeyCode.ENTER))).isEmpty();

        state.onKey(key('z'));
        state.onKey(key(KeyCode.RIGHT));
        assertThat(state.onKey(key(KeyCode.ENTER))).containsExactly(new Intent.Revert(NEWER));
    }

    @Test
    void a_revert_shows_its_counts_and_reloads_the_batches() {
        TuiState state = activity();

        List<Intent> after = state.review.reverted(new RevertAnswer(NEWER, 7, 2, 1));

        assertThat(state.mode.message())
                .isEqualTo(
                        "reverted batch B2: 7 deleted, 2 reopened; secret values deleted for"
                                + " good: 1");
        assertThat(load(after).screen()).isEqualTo(Screen.ACTIVITY);
        assertThat(state.review.activity.isWanted(NEWER)).isFalse();
    }

    @Test
    void the_batch_list_shows_counts_and_more() {
        assertThat(BatchLines.row(ACTIVITY.batches().get(0)).text())
                .isEqualTo("2026-11-10 08:00  scan  +12 −0 ~0  ornek-db");
        assertThat(BatchLines.batch(batch(NEWER, true, List.of())))
                .extracting(EntityLines.Line::text)
                .containsExactly(
                        "B2  2026-11-10 08:00  scan",
                        "revertible: z reverts it",
                        "Changes",
                        "  opened fact ornek-app-01 ip @prod 192.0.2.30 · scan",
                        "  closed fact ornek-app-01 ip @prod 192.0.2.21 · user");
    }
}
