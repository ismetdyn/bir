package io.github.ismetdyn.agentkb.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/**
 * ReviewApi on the wire (docs/CLIENTS.md §1): each call's method, path, query and body against the
 * contract files of fixtures/api/, ids path-encoded, only this machine taken (as KbApi).
 */
class ReviewApiTest {

    private static final String BATCH = "01KBTESTBATCH0000000000000Z";

    private static String contract(String file) throws IOException {
        return Files.readString(Path.of("..", "fixtures", "api", file), StandardCharsets.UTF_8);
    }

    @Test
    void a_server_on_another_machine_is_refused() {
        assertThatThrownBy(() -> new ReviewApi("http://192.0.2.10:7411", KbApi.INTERACTIVE))
                .isInstanceOf(KbException.class)
                .hasMessageContaining("must name this machine");
    }

    @Test
    void the_lists_ask_with_their_limit_and_the_activity_filter() throws IOException {
        try (ApiStub stub =
                new ApiStub()
                        .answer("GET", "/api/v1/conflicts", 200, contract("conflicts-answer.json"))
                        .answer("GET", "/api/v1/proposals", 200, contract("proposals-answer.json"))
                        .answer("GET", "/api/v1/activity", 200, contract("activity-answer.json"))
                        .answer(
                                "GET",
                                "/api/v1/activity/" + BATCH,
                                200,
                                contract("batch-answer.json"))
                        .answer("GET", "/api/v1/stale", 200, contract("search-answer.json"))) {
            ReviewApi api = new ReviewApi(stub.url(), KbApi.INTERACTIVE);

            assertThat(api.conflicts(500).conflicts()).hasSize(1);
            assertThat(api.proposals(500).more()).isEqualTo(2);
            assertThat(api.activity("agent", "2026-11-01T00:00:00Z", 500).batches()).hasSize(2);
            assertThat(api.activity(null, null, 7).more()).isEqualTo(48);
            assertThat(api.batch(BATCH, 500).blockedBy()).hasSize(1);
            assertThat(api.stale(500).hits()).hasSize(3);

            assertThat(stub.requests())
                    .extracting(r -> r.method() + " " + r.rawPath() + "?" + r.rawQuery())
                    .containsExactly(
                            "GET /api/v1/conflicts?limit=500",
                            "GET /api/v1/proposals?limit=500",
                            "GET /api/v1/activity?source=agent&since=2026-11-01T00%3A00%3A00Z"
                                    + "&limit=500",
                            "GET /api/v1/activity?limit=7",
                            "GET /api/v1/activity/" + BATCH + "?limit=500",
                            "GET /api/v1/stale?limit=500");
        }
    }

    @Test
    void the_writes_send_ids_in_the_path_and_only_their_own_fields() throws IOException {
        String edit = contract("edit-answer.json");
        try (ApiStub stub =
                new ApiStub()
                        .answer("POST", "/api/v1/conflicts/C%201/resolve", 200, edit)
                        .answer("POST", "/api/v1/proposals/P1/accept", 200, edit)
                        .answer("POST", "/api/v1/proposals/P1/reject", 200, edit)
                        .answer("POST", "/api/v1/facts/F1/verify", 200, edit)
                        .answer("POST", "/api/v1/revert", 200, contract("revert-answer.json"))) {
            ReviewApi api = new ReviewApi(stub.url(), KbApi.INTERACTIVE);

            api.resolve("C 1", "keep-old");
            api.accept("P1");
            api.reject("P1", null);
            api.reject("P1", "not \"now\"");
            assertThat(api.verify("F1").batch()).isEqualTo(BATCH);
            assertThat(api.revert(BATCH).deleted()).isEqualTo(7);

            assertThat(stub.requests())
                    .extracting(r -> r.method() + " " + r.rawPath() + " " + r.body())
                    .containsExactly(
                            "POST /api/v1/conflicts/C%201/resolve {\"resolution\": \"keep-old\"}",
                            "POST /api/v1/proposals/P1/accept {}",
                            "POST /api/v1/proposals/P1/reject {}",
                            "POST /api/v1/proposals/P1/reject {\"note\": \"not \\\"now\\\"\"}",
                            "POST /api/v1/facts/F1/verify {}",
                            "POST /api/v1/revert {\"batch\": \"" + BATCH + "\"}");
        }
    }
}
