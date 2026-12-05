package io.github.ismetdyn.agentkb.client.tui;

import static io.github.ismetdyn.agentkb.client.tui.TuiSamples.APP;
import static io.github.ismetdyn.agentkb.client.tui.TuiSamples.entity;
import static io.github.ismetdyn.agentkb.client.tui.TuiSamples.key;
import static io.github.ismetdyn.agentkb.client.tui.TuiSamples.ready;
import static io.github.ismetdyn.agentkb.client.tui.TuiSamples.type;
import static org.assertj.core.api.Assertions.assertThat;

import dev.tamboui.tui.event.KeyCode;
import io.github.ismetdyn.agentkb.api.CypherAnswer;
import io.github.ismetdyn.agentkb.api.EntityAnswer;
import io.github.ismetdyn.agentkb.client.tui.Mode.Focus;
import io.github.ismetdyn.agentkb.client.tui.Mode.Screen;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The data writes and reads of plan.md H8c: a new entity (+), closing the fact or relation at the
 * detail line (-) behind a question, the read-only Cypher console (Q) and the secrets screen (S).
 * The server checks everything; its refusal is shown as it came.
 */
class DataScreenTest {

    /** The detail lines of TuiSamples.entity: 4 is fact F1 (current), 5 is F0 (closed). */
    private static final int CURRENT_FACT = 4;

    private static final int CLOSED_FACT = 5;
    private static final int RELATION = 9;

    @Test
    void plus_opens_the_entity_form_and_enter_sends_what_was_typed() {
        TuiState state = ready();

        assertThat(state.onKey(key('+'))).isEmpty();
        assertThat(state.mode.focus()).isEqualTo(Focus.FORM);
        type(state, "Server");
        state.onKey(key(KeyCode.TAB));
        type(state, "ornek-app-02");
        long form = state.forms.form().id();

        assertThat(state.onKey(key(KeyCode.ENTER)))
                .containsExactly(new Intent.AddEntity("Server", "ornek-app-02", form));
        assertThat(state.mode.focus()).isEqualTo(Focus.FORM);
    }

    @Test
    void the_type_field_offers_the_schemas_entity_types() {
        TuiState state = ready();
        state.onKey(key('+'));

        state.onKey(key(KeyCode.DOWN));

        assertThat(state.forms.form().fields().get(0).value()).isEqualTo("Server");
    }

    @Test
    void a_refused_entity_keeps_the_form_open_with_the_servers_words() {
        TuiState state = ready();
        state.onKey(key('+'));
        Intent sent = state.onKey(key(KeyCode.ENTER)).get(0);

        state.failed(sent, "id or type is missing; Send {\"id\": <new id>}", false);

        assertThat(state.mode.focus()).isEqualTo(Focus.FORM);
        assertThat(state.forms.form().error()).startsWith("id or type is missing");
    }

    @Test
    void an_added_entity_closes_the_form_and_names_its_batch() {
        TuiState state = ready();
        state.onKey(key('+'));
        type(state, "Server");
        state.onKey(key(KeyCode.TAB));
        type(state, "ornek-app-02");
        Intent sent = state.onKey(key(KeyCode.ENTER)).get(0);

        state.written(sent, "B9", 0);

        assertThat(state.mode.focus()).isEqualTo(Focus.LIST);
        assertThat(state.mode.message()).startsWith("added entity ornek-app-02; batch B9");
    }

    @Test
    void minus_closes_the_fact_at_the_detail_line_after_the_question() {
        TuiState state = atLine(ready(), CURRENT_FACT);

        assertThat(state.onKey(key('-'))).isEmpty();
        assertThat(state.mode.focus()).isEqualTo(Focus.CONFIRM);
        assertThat(state.forms.question().lines().get(0))
                .isEqualTo("Close fact ip @prod = 192.0.2.21 of " + APP + "?");
        assertThat(state.onKey(key(KeyCode.ENTER))).isEmpty();

        state.onKey(key('-'));
        state.onKey(key(KeyCode.RIGHT));
        assertThat(state.onKey(key(KeyCode.ENTER)))
                .containsExactly(new Intent.CloseFact("F1", APP, "ip"));
    }

    @Test
    void minus_closes_an_open_relation_at_the_detail_line() {
        TuiState state = ready();
        EntityAnswer record = entity(APP, "current");
        List<EntityAnswer.Relation> relations = new ArrayList<>(record.relations());
        EntityAnswer.Relation ended = relations.get(0);
        relations.set(
                0,
                new EntityAnswer.Relation(
                        "R2",
                        "RUNS",
                        true,
                        ended.other(),
                        null,
                        "user",
                        ended.validFrom(),
                        ended.observedAt(),
                        null));
        state.entityLoaded(
                APP,
                new EntityAnswer(
                        APP,
                        record.type(),
                        record.status(),
                        record.summary(),
                        record.aliases(),
                        record.facts(),
                        relations,
                        record.secrets()));
        atLine(state, RELATION);

        state.onKey(key('-'));
        assertThat(state.forms.question().lines().get(0))
                .isEqualTo("Close relation RUNS → ornek-lb of " + APP + "?");
        state.onKey(key(KeyCode.RIGHT));
        assertThat(state.onKey(key(KeyCode.ENTER)))
                .containsExactly(new Intent.CloseRelation("R2", APP, "RUNS"));
    }

    @Test
    void a_closed_fact_an_ended_relation_and_other_lines_are_not_closed() {
        TuiState state = atLine(ready(), CLOSED_FACT);
        assertThat(state.onKey(key('-'))).isEmpty();
        assertThat(state.mode.message()).isEqualTo("close: closed already");

        atLine(state, RELATION);
        state.onKey(key('-'));
        assertThat(state.mode.message()).isEqualTo("close: closed already");

        atLine(state, 0);
        state.onKey(key('-'));
        assertThat(state.mode.message()).isEqualTo("close: the line is not a fact or a relation");
        assertThat(state.mode.focus()).isEqualTo(Focus.DETAIL);
    }

    @Test
    void close_works_on_the_detail_line_not_from_the_list() {
        TuiState state = ready();

        assertThat(state.onKey(key('-'))).isEmpty();

        assertThat(state.mode.message())
                .isEqualTo("close: open the detail (↵) and move to a fact or relation");
    }

    @Test
    void a_written_close_says_what_closed() {
        TuiState state = ready();

        state.written(new Intent.CloseFact("F1", APP, "ip"), "B9", 0);
        assertThat(state.mode.message()).startsWith("closed fact ip of " + APP + "; batch B9");

        state.written(new Intent.CloseRelation("R2", APP, "RUNS"), "B8", 0);
        assertThat(state.mode.message())
                .startsWith("closed relation RUNS of " + APP + "; batch B8");
    }

    @Test
    void the_query_goes_out_and_its_table_comes_on_the_cypher_screen() {
        TuiState state = ready();
        state.onKey(key('Q'));
        type(state, "MATCH (e) RETURN e.id");
        long form = state.forms.form().id();

        List<Intent> sent = state.onKey(key(KeyCode.ENTER));
        Intent.Query query = (Intent.Query) sent.get(0);
        assertThat(query.query()).isEqualTo("MATCH (e) RETURN e.id");
        assertThat(query.form()).isEqualTo(form);

        state.queried(
                query,
                new CypherAnswer(
                        List.of("id", "ports"),
                        List.of(new CypherAnswer.Row(List.of(APP, "[22, 8080]"))),
                        true));

        assertThat(state.mode.screen()).isEqualTo(Screen.CYPHER);
        assertThat(state.mode.focus()).isEqualTo(Focus.LIST);
        assertThat(state.review.cypher.items()).hasSize(1);
        assertThat(state.review.columns()).containsExactly("id", "ports");
        assertThat(state.review.isTruncated()).isTrue();
    }

    @Test
    void a_refused_query_stays_in_the_form_and_the_screen_stays() {
        TuiState state = ready();
        state.onKey(key('Q'));
        type(state, "CREATE (n)");
        Intent sent = state.onKey(key(KeyCode.ENTER)).get(0);

        state.failed(sent, "only read-only queries are allowed", false);

        assertThat(state.mode.focus()).isEqualTo(Focus.FORM);
        assertThat(state.forms.form().error()).isEqualTo("only read-only queries are allowed");
        assertThat(state.mode.screen()).isEqualTo(Screen.RECORDS);
    }

    @Test
    void the_query_form_starts_with_the_last_query_and_reload_runs_it_again() {
        TuiState state = ReviewSamples.on(Screen.CYPHER);

        state.onKey(key('Q'));
        assertThat(state.forms.form().fields().get(0).value()).isEqualTo(ReviewSamples.QUERY);
        state.onKey(key(KeyCode.ESCAPE));

        state.onKey(key(':'));
        type(state, "reload");
        List<Intent> again = state.onKey(key(KeyCode.ENTER));
        assertThat(again).hasSize(1).first().isInstanceOf(Intent.Query.class);
        assertThat(((Intent.Query) again.get(0)).query()).isEqualTo(ReviewSamples.QUERY);
    }

    @Test
    void S_lists_the_secrets_by_name_and_placeholder() {
        TuiState state = ReviewSamples.on(Screen.SECRETS);

        assertThat(state.mode.screen()).isEqualTo(Screen.SECRETS);
        assertThat(state.review.secrets.items()).hasSize(2);
        assertThat(ToolLines.row(state.review.secrets.items().get(0)).text())
                .contains("ornek-lb/prod/panel-admin")
                .contains("kb:secret/ornek-lb/prod/panel-admin")
                .contains("value on this machine");
    }

    /** The detail opened and moved to {@code line} from the top. */
    private static TuiState atLine(TuiState state, int line) {
        state.onKey(key(KeyCode.ESCAPE));
        state.onKey(key(KeyCode.ENTER));
        for (int i = 0; i < 20; i++) {
            state.onKey(key('k'));
        }
        for (int i = 0; i < line; i++) {
            state.onKey(key('j'));
        }
        assertThat(state.mode.focus()).isEqualTo(Focus.DETAIL);
        assertThat(state.detail.scroll()).isEqualTo(line);
        return state;
    }
}
