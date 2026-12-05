package io.github.ismetdyn.agentkb.server.write;

import static io.github.ismetdyn.agentkb.server.write.WriteRequests.PROD;
import static io.github.ismetdyn.agentkb.server.write.WriteRequests.fact;
import static io.github.ismetdyn.agentkb.server.write.WriteRequests.request;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import io.github.ismetdyn.agentkb.core.model.Source;
import io.github.ismetdyn.agentkb.server.snapshot.SnapshotFormat.Edge;
import io.github.ismetdyn.agentkb.server.snapshot.SnapshotFormat.Node;
import io.github.ismetdyn.agentkb.server.snapshot.SnapshotFormat.Snapshot;
import io.github.ismetdyn.agentkb.server.write.GraphEdits.Resolution;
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
 * Verify and accept-new write a stored value again as user (ADR-0025 decisions 11 and 19), so they
 * check it as a new write would (invariant 2): a value that looks like a secret or that a Secret
 * holds on this machine is refused, and so is one with hidden characters (format or control other
 * than tab and line break), which the user should edit explicitly. A refusal changes nothing.
 */
class GraphEditsVerifySafetyTest {

    private static final String HOST = "zz-verify-safe";
    private static final Instant T1 = Instant.parse("2026-01-15T09:00:00Z");
    private static final Instant T2 = Instant.parse("2026-03-01T09:00:00Z");
    private static final String AT = "2026-01-15T09:00:00Z";
    private static final String STORED = "kbtestStoredValue4711";
    private static final String SECRET_LOOKING = "password=" + "Sup3rS3cretZZ7";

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

    /** An agent fact of {@code value} to verify, and a value waiting next to a user_stated one. */
    private String[] factAndWaiting(String value) {
        String agent =
                graph.write(request(Source.AGENT, HOST, T1, fact("os", value, PROD)))
                        .added()
                        .getFirst();
        graph.write(request(Source.USER_STATED, HOST, T1, fact("db_name", "kbtest_db", PROD)));
        String waiting =
                graph.write(request(Source.AGENT, HOST, T2, fact("db_name", value, PROD)))
                        .conflicts()
                        .getFirst();
        return new String[] {agent, waiting};
    }

    private void assertBothRefused(String agent, String waiting, String hint) {
        Map<String, Object> before = graph.state();
        WriteRejectedException verify =
                catchThrowableOfType(
                        WriteRejectedException.class, () -> graph.writes.edits().verifyFact(agent));
        WriteRejectedException accept =
                catchThrowableOfType(
                        WriteRejectedException.class,
                        () -> graph.writes.edits().resolveConflict(waiting, Resolution.ACCEPT_NEW));

        assertThat(verify).as("verify").isNotNull();
        assertThat(accept).as("accept-new").isNotNull();
        assertThat(verify.hint()).contains(hint);
        assertThat(accept.hint()).contains(hint);
        assertThat(graph.state()).isEqualTo(before);
    }

    @Test
    void a_value_a_secret_holds_on_this_machine_is_refused() {
        String[] ids = factAndWaiting(STORED);
        graph.writes.putSecret(HOST + "/prod/kbtest-pw", STORED);

        assertBothRefused(ids[0], ids[1], "stored as a secret");
    }

    /** No REST write takes such a value; an imported snapshot row can carry one (invariant 11). */
    @Test
    void a_value_that_looks_like_a_secret_is_refused() {
        graph.writes
                .maintenance()
                .importRecords(
                        new Snapshot(
                                List.of(
                                        new Node(
                                                HOST,
                                                List.of("Entity", "Server"),
                                                Map.of("aliases", List.of(), "status", "current")),
                                        factRow("01ZZFACTSAFE00000000000001", "os", "agent", "ok"),
                                        factRow(
                                                "01ZZFACTSAFE00000000000002",
                                                "db_name",
                                                "user_stated",
                                                "ok"),
                                        factRow(
                                                "01ZZFACTSAFE00000000000003",
                                                "db_name",
                                                "agent",
                                                "conflict")),
                                List.of(
                                        hasFact("01ZZFACTSAFE00000000000001"),
                                        hasFact("01ZZFACTSAFE00000000000002"),
                                        hasFact("01ZZFACTSAFE00000000000003"))));

        assertBothRefused(
                "01ZZFACTSAFE00000000000001", "01ZZFACTSAFE00000000000003", "kb secret set");
    }

    @Test
    void a_value_with_hidden_characters_is_refused_for_an_explicit_edit() {
        String[] ids = factAndWaiting("rhel\u202e 9");

        assertBothRefused(ids[0], ids[1], "it contains hidden characters");
    }

    private static Node factRow(String id, String key, String source, String status) {
        String value = "user_stated".equals(source) ? "kbtest_db" : SECRET_LOOKING;
        return new Node(
                id,
                List.of("Fact"),
                Map.of(
                        "env", PROD,
                        "key", key,
                        "value", value,
                        "source", source,
                        "status", status,
                        "valid_from", AT,
                        "observed_at", AT));
    }

    private static Edge hasFact(String fact) {
        return new Edge(fact + "-E", "HAS_FACT", HOST, fact, Map.of());
    }
}
