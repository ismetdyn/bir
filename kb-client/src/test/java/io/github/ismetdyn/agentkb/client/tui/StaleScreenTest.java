package io.github.ismetdyn.agentkb.client.tui;

import static io.github.ismetdyn.agentkb.client.tui.ReviewSamples.stale;
import static io.github.ismetdyn.agentkb.client.tui.TuiSamples.APP;
import static io.github.ismetdyn.agentkb.client.tui.TuiSamples.entity;
import static io.github.ismetdyn.agentkb.client.tui.TuiSamples.key;
import static org.assertj.core.api.Assertions.assertThat;

import dev.tamboui.tui.event.KeyCode;
import io.github.ismetdyn.agentkb.api.EntityAnswer;
import io.github.ismetdyn.agentkb.client.tui.Mode.Focus;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The stale screen (plan.md H8b): the facts to check again; "doğruladım" (v) writes the chosen
 * fact's value again as user (ADR-0022 #22), behind a question that starts on Cancel. A closed fact
 * or one waiting as a conflict is not verified here.
 */
class StaleScreenTest {

    @Test
    void v_asks_first_and_writes_the_same_value_as_user() {
        TuiState state = stale(entity(APP, "current"));

        assertThat(state.onKey(key('v'))).isEmpty();
        assertThat(state.mode.focus()).isEqualTo(Focus.CONFIRM);
        assertThat(state.onKey(key(KeyCode.ENTER))).isEmpty();

        state.onKey(key('v'));
        state.onKey(key(KeyCode.RIGHT));
        assertThat(state.onKey(key(KeyCode.ENTER)))
                .containsExactly(new Intent.Verify("F1", APP, "ip"));
    }

    @Test
    void the_fact_is_chosen_in_the_detail_and_a_closed_one_is_not_verified() {
        TuiState state = stale(entity(APP, "current"));
        state.onKey(key(KeyCode.ENTER));
        assertThat(state.mode.focus()).isEqualTo(Focus.DETAIL);

        state.onKey(key('j'));
        state.onKey(key('j'));

        assertThat(state.review.stale.line()).isEqualTo(1);
        assertThat(state.onKey(key('v'))).isEmpty();
        assertThat(state.mode.message()).isEqualTo("verify: a closed fact is history");
    }

    @Test
    void a_fact_waiting_as_a_conflict_is_resolved_on_the_conflicts_screen() {
        EntityAnswer record = entity(APP, "current");
        List<EntityAnswer.Fact> facts = new ArrayList<>(record.facts());
        EntityAnswer.Fact fact = facts.get(0);
        facts.set(
                0,
                new EntityAnswer.Fact(
                        fact.id(),
                        fact.key(),
                        fact.value(),
                        fact.env(),
                        "agent",
                        "conflict",
                        fact.validFrom(),
                        fact.observedAt(),
                        null,
                        null,
                        null));
        TuiState state =
                stale(
                        new EntityAnswer(
                                APP, "Server", "current", null, List.of(), facts, List.of(),
                                List.of()));

        assertThat(state.onKey(key('v'))).isEmpty();
        assertThat(state.mode.message()).isEqualTo("verify: it waits as a conflict; c resolves it");
    }

    /** The server's refusal of a verify (a hidden character, a secret) shows as it came. */
    @Test
    void a_refused_verify_shows_the_servers_error_and_hint() {
        TuiState state = stale(entity(APP, "current"));
        String refusal =
                "the server answered 400: the value holds hidden characters; edit the value"
                        + " explicitly (kb fact set) — it contains hidden characters";

        state.failed(new Intent.Verify("F1", APP, "ip"), refusal, false);

        assertThat(state.mode.message()).isEqualTo(refusal);
        assertThat(state.mode.isError()).isTrue();
        assertThat(state.mode.isServerUp()).isTrue();
    }

    @Test
    void the_detail_lists_every_fact_with_its_last_sighting() {
        assertThat(ReviewLines.facts(entity(APP, "current")))
                .extracting(EntityLines.Line::text)
                .containsExactly(
                        "  ip @prod  192.0.2.21  user 2026-05-10  seen 2026-05-10",
                        "  ip @prod  192.0.2.20  scan 2026-01-10  [closed 2026-05-10]  seen"
                                + " 2026-01-10");
    }
}
