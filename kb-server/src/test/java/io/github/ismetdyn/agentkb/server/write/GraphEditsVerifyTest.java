package io.github.ismetdyn.agentkb.server.write;

import static io.github.ismetdyn.agentkb.server.write.WriteHarness.UPDATED_AT;
import static io.github.ismetdyn.agentkb.server.write.WriteRequests.PROD;
import static io.github.ismetdyn.agentkb.server.write.WriteRequests.fact;
import static io.github.ismetdyn.agentkb.server.write.WriteRequests.request;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import io.github.ismetdyn.agentkb.core.model.Source;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * {@code POST /facts/{id}/verify}, kb tui's "doğruladım" (ADR-0022 decision 22, ADR-0025): the
 * stored key, value and env of an open fact written again as user, in one batch of its own with no
 * Episode. The value is the graph's, never one a client sends back, so a value the client would
 * draw differently (a bidi mark) stays byte for byte. A lower source's fact is replaced and kb
 * revert gives it back; a closed fact or one waiting as a conflict is refused.
 */
class GraphEditsVerifyTest {

    private static final String HOST = "zz-verify-host";
    private static final Instant T1 = Instant.parse("2026-01-15T09:00:00Z");
    // U+202E (right-to-left override): kb strips it from what it prints, the graph keeps it.
    private static final String BIDI_VALUE = "h1‮.example";

    private static final String EPISODES = "MATCH (e:Episode) RETURN e.id AS id ORDER BY id";

    @TempDir Path dir;

    private WriteHarness graph;

    @BeforeEach
    void openGraph() throws IOException {
        graph = WriteHarness.open(dir);
    }

    @AfterEach
    void closeGraph() {
        graph.close();
    }

    private String scanFact(String key, String value) {
        return graph.write(request(Source.SCAN, HOST, T1, fact(key, value, PROD)))
                .added()
                .getFirst();
    }

    @Test
    void a_lower_sources_fact_is_replaced_by_the_same_value_from_user() {
        String scanned = scanFact("os", BIDI_VALUE);
        List<Map<String, Object>> episodes = graph.rows(EPISODES, Map.of());

        EditResult result = graph.writes.edits().verifyFact(scanned);

        List<Map<String, Object>> open = graph.openFacts(HOST, "os", PROD);
        assertThat(open).hasSize(1);
        assertThat(open.getFirst())
                .containsEntry("value", BIDI_VALUE)
                .containsEntry("source", "user")
                .containsEntry("batch", result.batch())
                .containsEntry("valid_from", WriteRequests.time(T1));
        assertThat(
                        graph.rows(
                                "MATCH (n:Fact {id: $new})-[:SUPERSEDES]->(o:Fact {id: $old})"
                                        + " RETURN o.valid_to AS closed",
                                Map.of("new", open.getFirst().get("id"), "old", scanned)))
                .hasSize(1);
        assertThat(graph.rows(EPISODES, Map.of())).isEqualTo(episodes);
    }

    @Test
    void reverting_a_verify_gives_back_the_graph_as_it_was() {
        scanFact("os", BIDI_VALUE);
        String scanned = graph.openFacts(HOST, "os", PROD).getFirst().get("id").toString();
        Map<String, Object> before = graph.state(UPDATED_AT);

        EditResult result = graph.writes.edits().verifyFact(scanned);
        assertThat(graph.state(UPDATED_AT)).as("precondition").isNotEqualTo(before);
        graph.writes.maintenance().revert(result.batch());

        assertThat(graph.stateWithoutRevertMarkers(UPDATED_AT)).isEqualTo(before);
    }

    @Test
    void a_users_own_fact_is_only_seen_again() {
        String own =
                graph.write(request(Source.USER, HOST, T1, fact("os", BIDI_VALUE, PROD)))
                        .added()
                        .getFirst();

        graph.writes.edits().verifyFact(own);

        List<Map<String, Object>> open = graph.openFacts(HOST, "os", PROD);
        assertThat(open).hasSize(1);
        assertThat(open.getFirst())
                .containsEntry("id", own)
                .containsEntry("value", BIDI_VALUE)
                .containsEntry("valid_from", WriteRequests.time(T1));
        assertThat(open.getFirst().get("observed_at")).isNotEqualTo(WriteRequests.time(T1));
    }

    @Test
    void a_closed_fact_or_one_waiting_as_a_conflict_is_refused_and_nothing_changes() {
        String closed = scanFact("os", "rhel 9");
        graph.writes.edits().closeFact(closed);
        graph.write(request(Source.USER_STATED, HOST, T1, fact("hostname", "h1.example", PROD)));
        String waiting =
                graph.write(
                                request(
                                        Source.AGENT,
                                        HOST,
                                        T1.plusSeconds(60),
                                        fact("hostname", "h2.example", PROD)))
                        .conflicts()
                        .getFirst();
        Map<String, Object> before = graph.state();

        for (String id : List.of(closed, waiting, "01KBTESTUNKNOWN00000000000")) {
            WriteRejectedException refused =
                    catchThrowableOfType(
                            WriteRejectedException.class,
                            () -> graph.writes.edits().verifyFact(id));
            assertThat(refused).as(id).isNotNull();
            assertThat(refused.hint()).as(id).isNotBlank();
        }
        assertThat(graph.state()).isEqualTo(before);
    }
}
