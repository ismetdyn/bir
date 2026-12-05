package io.github.ismetdyn.agentkb.client.tui;

import static io.github.ismetdyn.agentkb.client.tui.PilotHarness.APP;
import static io.github.ismetdyn.agentkb.client.tui.TuiSamples.contract;
import static org.assertj.core.api.Assertions.assertThat;

import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.pilot.Pilot;
import io.github.ismetdyn.agentkb.client.ApiStub;
import java.io.IOException;
import java.time.Duration;
import org.junit.jupiter.api.Test;

/**
 * The review screens of {@code kb tui} end to end under TamboUI's Pilot (plan.md H8b): the real
 * TuiLoop, TuiState and TuiView against a stub that answers with the contract files of
 * fixtures/api/; each write goes out only after its question's second button is chosen.
 */
class ReviewPilotTest {

    private static final String CONFLICT = "01M61GCWC0YQ7CBPWNDRQC5FX5";
    private static final String BLOCKED = "01KBTESTBATCH0000000000000Z";
    private static final String FREE = "01KBTESTBATCH0000000000000Y";
    private static final String HOSTILE_PROPOSALS =
            "{\"proposals\": [{\"id\": \"P1\", \"kind\": \"archive\", \"status\": \"open\","
                    + " \"by\": \"agent\", \"target\": \"ornek-app-00\","
                    + " \"content\": \"ornek-app-00 kapandı\\n\\u001b[2J\\u202eeski sunucu\","
                    + " \"evidence\": \"README.md\", \"reviewNote\": null},"
                    + " {\"id\": \"P0\", \"kind\": \"schema\", \"status\": \"rejected\","
                    + " \"by\": \"curator\", \"target\": null, \"content\": \"name: rack\","
                    + " \"evidence\": null, \"reviewNote\": \"gerek yok\"}], \"more\": 0}";
    private static final String FREE_BATCH =
            "{\"batch\": \""
                    + FREE
                    + "\", \"at\": \"2026-11-09T08:00:00Z\", \"sources\": [\"user\"],"
                    + " \"revertible\": true, \"blockedBy\": [], \"changes\": [], \"more\": 0}";

    private static ApiStub stub() throws IOException {
        String edit = contract("edit-answer.json");
        return new ApiStub()
                .answer("GET", "/api/v1/schema", 200, contract("schema-answer.json"))
                .answer("GET", "/api/v1/entities", 200, contract("entity-list-answer.json"))
                .answer("GET", APP, 200, contract("entity-answer.json"))
                .answer("POST", "/api/v1/facts/01KBTESTFACT1/verify", 200, edit)
                .answer("GET", "/api/v1/conflicts", 200, contract("conflicts-answer.json"))
                .answer("POST", "/api/v1/conflicts/" + CONFLICT + "/resolve", 200, edit)
                .answer("GET", "/api/v1/proposals", 200, HOSTILE_PROPOSALS)
                .answer("POST", "/api/v1/proposals/P1/reject", 200, edit)
                .answer("POST", "/api/v1/proposals/P1/accept", 200, edit)
                .answer("GET", "/api/v1/activity", 200, contract("activity-answer.json"))
                .answer("GET", "/api/v1/activity/" + BLOCKED, 200, contract("batch-answer.json"))
                .answer("GET", "/api/v1/activity/" + FREE, 200, FREE_BATCH)
                .answer("POST", "/api/v1/revert", 200, contract("revert-answer.json"))
                .answer("GET", "/api/v1/stale", 200, contract("search-answer.json"));
    }

    @Test
    void a_conflict_is_shown_side_by_side_and_accept_new_goes_out_after_the_question()
            throws Exception {
        try (PilotHarness tui = PilotHarness.on(stub())) {
            tui.awaitScreen("ornek-app-01  Server");
            Pilot pilot = tui.pilot();

            pilot.press('c');
            tui.awaitScreen("agent 2026-10-28");
            tui.awaitScreen("user 2026-05-10");
            assertThat(tui.text()).contains("Current").contains("Pending").contains("192.0.2.25");

            pilot.press('n');
            tui.awaitScreen("[ Cancel ]");
            pilot.press(KeyCode.RIGHT);
            pilot.press(KeyCode.ENTER);

            tui.awaitScreen("resolved conflict " + CONFLICT + " (accept-new)");
            assertThat(lastPost(tui).rawPath()).endsWith("/resolve");
            assertThat(lastPost(tui).body()).isEqualTo("{\"resolution\": \"accept-new\"}");
        }
    }

    @Test
    void proposals_show_their_content_per_line_and_reject_sends_the_note() throws Exception {
        try (PilotHarness tui = PilotHarness.on(stub())) {
            tui.awaitScreen("ornek-app-01  Server");
            Pilot pilot = tui.pilot();

            pilot.press('p');
            tui.awaitScreen("  ornek-app-00 kapandı");
            assertThat(tui.text())
                    .contains("  [2Jeski sunucu")
                    .contains("[rejected]")
                    .doesNotContain("\u001b")
                    .doesNotContain("\u202e");

            pilot.press('x');
            tui.awaitScreen("note: ");
            "eski".chars().forEach(c -> pilot.press((char) c));
            pilot.press(KeyCode.RIGHT);
            pilot.press(KeyCode.ENTER);

            tui.awaitScreen("rejected proposal P1");
            assertThat(lastPost(tui).body()).isEqualTo("{\"note\": \"eski\"}");
        }
    }

    @Test
    void activity_names_what_blocks_a_revert_and_reverts_a_free_batch() throws Exception {
        try (PilotHarness tui = PilotHarness.on(stub())) {
            tui.awaitScreen("ornek-app-01  Server");
            Pilot pilot = tui.pilot();

            pilot.press('l');
            tui.awaitScreen("blocked: the server says this batch cannot be reverted");
            pilot.press('z');
            tui.awaitScreen("revert these later batches first: 01KBTESTBATCH00000000000010");

            pilot.press('j');
            tui.awaitScreen("revertible: z reverts it");
            pilot.press('z');
            tui.awaitScreen("[ Revert ]");
            pilot.press(KeyCode.RIGHT);
            pilot.press(KeyCode.ENTER);

            tui.awaitScreen("reverted batch " + BLOCKED + ": 7 deleted, 2 reopened");
            assertThat(lastPost(tui).body()).isEqualTo("{\"batch\": \"" + FREE + "\"}");
        }
    }

    @Test
    void the_activity_filter_goes_to_the_server() throws Exception {
        try (PilotHarness tui = PilotHarness.on(stub())) {
            tui.awaitScreen("ornek-app-01  Server");
            Pilot pilot = tui.pilot();

            pilot.press('l');
            tui.awaitScreen("+12 −0 ~0");
            pilot.press('f');
            "agent".chars().forEach(c -> pilot.press((char) c));
            pilot.press(KeyCode.ENTER);

            tui.await(
                    () ->
                            tui.server().requests().stream()
                                    .anyMatch(r -> "source=agent&limit=500".equals(r.rawQuery())),
                    "no filtered activity request");
            tui.awaitScreen("[source: agent]");
        }
    }

    @Test
    void accept_goes_out_after_the_question_with_an_empty_body() throws Exception {
        try (PilotHarness tui = PilotHarness.on(stub())) {
            tui.awaitScreen("ornek-app-01  Server");
            Pilot pilot = tui.pilot();

            pilot.press('p');
            tui.awaitScreen("  ornek-app-00 kapandı");
            pilot.press('y');
            tui.awaitScreen("[ Accept ]");
            pilot.press(KeyCode.RIGHT);
            pilot.press(KeyCode.ENTER);

            tui.awaitScreen("accepted proposal P1");
            assertThat(lastPost(tui).rawPath()).isEqualTo("/api/v1/proposals/P1/accept");
            assertThat(lastPost(tui).body()).isEqualTo("{}");
        }
    }

    /** As for a record: a batch the selection passed over while another loaded is not asked for. */
    @Test
    void a_batch_passed_over_while_loading_is_not_requested() throws Exception {
        ApiStub slow = stub().delay("GET", "/api/v1/activity/" + BLOCKED, Duration.ofMillis(600));
        try (PilotHarness tui = PilotHarness.on(slow)) {
            tui.awaitScreen("ornek-app-01  Server");
            tui.pilot().press('l');
            tui.await(() -> requested(slow, BLOCKED) == 1, "the first batch not asked for");

            tui.pilot().press('j');
            tui.pilot().press('k');

            tui.await(() -> requested(slow, BLOCKED) == 2, "the first batch not asked again");
            tui.awaitScreen("later batches first");
            assertThat(requested(slow, FREE)).isZero();
        }
    }

    @Test
    void verifying_a_stale_fact_sends_only_its_id() throws Exception {
        try (PilotHarness tui = PilotHarness.on(stub())) {
            tui.awaitScreen("ornek-app-01  Server");
            Pilot pilot = tui.pilot();

            pilot.press('s');
            tui.awaitScreen("seen 2026-10-01");
            pilot.press('v');
            tui.awaitScreen("[ Verified ]");
            pilot.press(KeyCode.RIGHT);
            pilot.press(KeyCode.ENTER);

            tui.awaitScreen("verified ip on ornek-app-01; batch 01KBTESTBATCH0000000000000Z");
            assertThat(lastPost(tui).rawPath()).isEqualTo("/api/v1/facts/01KBTESTFACT1/verify");
            assertThat(lastPost(tui).body()).isEqualTo("{}");
        }
    }

    private static long requested(ApiStub server, String batch) {
        return server.requests().stream()
                .filter(r -> r.rawPath().equals("/api/v1/activity/" + batch))
                .count();
    }

    private static ApiStub.Request lastPost(PilotHarness tui) {
        return tui.server().requests().stream()
                .filter(request -> request.method().equals("POST"))
                .reduce((first, last) -> last)
                .orElseThrow(() -> new AssertionError("no POST request"));
    }
}
