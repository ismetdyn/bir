package io.github.ismetdyn.agentkb.client.tui;

import static io.github.ismetdyn.agentkb.client.tui.ReviewSamples.PROPOSALS;
import static io.github.ismetdyn.agentkb.client.tui.ReviewSamples.proposals;
import static io.github.ismetdyn.agentkb.client.tui.TuiSamples.key;
import static io.github.ismetdyn.agentkb.client.tui.TuiSamples.type;
import static org.assertj.core.api.Assertions.assertThat;

import dev.tamboui.tui.event.KeyCode;
import io.github.ismetdyn.agentkb.client.tui.Mode.Focus;
import org.junit.jupiter.api.Test;

/**
 * The proposals screen (plan.md H8b): every status in the server's order, the reviewed ones faded
 * and marked (invariant 12); content and evidence a line each, indented; accept and reject (with an
 * optional note) behind a question that starts on Cancel.
 */
class ProposalScreenTest {

    @Test
    void reviewed_proposals_stay_listed_faded_and_marked() {
        TuiState state = proposals();

        assertThat(state.review.proposals.items()).hasSize(2);
        assertThat(ReviewLines.row(PROPOSALS.proposals().get(0)))
                .isEqualTo(
                        new EntityLines.Line(
                                "P1  archive  open  by agent  → ornek-app-00", false, false));
        assertThat(ReviewLines.row(PROPOSALS.proposals().get(1)))
                .isEqualTo(new EntityLines.Line("P0  schema  [rejected]  by curator", true, false));
    }

    @Test
    void content_and_evidence_are_indented_one_line_each() {
        assertThat(ReviewLines.proposal(PROPOSALS.proposals().get(0)))
                .extracting(EntityLines.Line::text)
                .containsExactly(
                        "P1  archive  open  by agent  → ornek-app-00",
                        "content",
                        "  first line",
                        "   second line",
                        "evidence",
                        "  README.md",
                        "  line 2");
        assertThat(ReviewLines.proposal(PROPOSALS.proposals().get(1)))
                .extracting(EntityLines.Line::text)
                .containsExactly(
                        "P0  schema  [rejected]  by curator",
                        "content",
                        "  name: rack",
                        "note",
                        "  not needed");
    }

    @Test
    void accept_asks_first_and_runs_only_on_the_accept_button() {
        TuiState state = proposals();

        state.onKey(key('y'));
        assertThat(state.mode.focus()).isEqualTo(Focus.CONFIRM);
        assertThat(state.onKey(key(KeyCode.ENTER))).isEmpty();

        state.onKey(key('y'));
        state.onKey(key(KeyCode.RIGHT));
        assertThat(state.onKey(key(KeyCode.ENTER))).containsExactly(new Intent.Accept("P1"));
    }

    @Test
    void a_reviewed_proposal_cannot_be_accepted_or_rejected_again() {
        TuiState state = proposals();
        state.onKey(key('j'));

        assertThat(state.onKey(key('y'))).isEmpty();
        assertThat(state.mode.message()).isEqualTo("accept: rejected already");
        assertThat(state.onKey(key('x'))).isEmpty();
        assertThat(state.mode.focus()).isEqualTo(Focus.LIST);
    }

    /** In the reject question letters are the note's, y and n included; ←/→ still choose. */
    @Test
    void reject_takes_a_typed_note_and_sends_it_with_the_reject_button() {
        TuiState state = proposals();
        state.onKey(key('x'));

        type(state, "yanlış qn");
        state.onKey(key(KeyCode.BACKSPACE));
        assertThat(state.forms.question().note()).isEqualTo("yanlış q");
        assertThat(state.forms.question().chosen()).isFalse();
        state.onPaste("\tmore\n");
        state.onKey(key(KeyCode.RIGHT));

        assertThat(state.onKey(key(KeyCode.ENTER)))
                .containsExactly(new Intent.Reject("P1", "yanlış q more "));
    }

    @Test
    void a_blank_note_is_no_note() {
        TuiState state = proposals();
        state.onKey(key('x'));
        type(state, "  ");
        state.onKey(key(KeyCode.RIGHT));

        assertThat(state.onKey(key(KeyCode.ENTER))).containsExactly(new Intent.Reject("P1", null));
    }
}
