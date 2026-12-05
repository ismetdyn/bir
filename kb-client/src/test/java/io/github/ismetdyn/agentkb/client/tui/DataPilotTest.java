package io.github.ismetdyn.agentkb.client.tui;

import static io.github.ismetdyn.agentkb.client.tui.TuiSamples.contract;
import static org.assertj.core.api.Assertions.assertThat;

import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.pilot.Pilot;
import io.github.ismetdyn.agentkb.client.ApiStub;
import org.junit.jupiter.api.Test;

/**
 * The data screens of plan.md H8c end to end under TamboUI's Pilot: the real TuiLoop, TuiState and
 * TuiView against a stub with the contract files of fixtures/api/. The server's refusal (a missing
 * field, CypherGuard) is shown as it came; a secret value is never asked for nor shown.
 */
class DataPilotTest {

    /** A value the secrets answer should never carry; if a server sent it, kb tui drops it. */
    private static final String FAKE_VALUE = "kbtest-FAKE-secret-value-9f3a";

    @Test
    void a_new_entity_without_an_id_shows_the_servers_refusal_in_the_form() throws Exception {
        ApiStub stub =
                PilotHarness.stub(contract("entity-answer.json"))
                        .answer(
                                "POST",
                                "/api/v1/entities",
                                400,
                                "{\"error\": \"id or type is missing\","
                                        + " \"hint\": \"Send {\\\"id\\\": <new id>}\"}");
        try (PilotHarness tui = PilotHarness.on(stub)) {
            tui.awaitScreen("ornek-app-01  Server");
            Pilot pilot = tui.pilot();

            pilot.press('+');
            tui.awaitScreen("Add an entity");
            "Server".chars().forEach(c -> pilot.press((char) c));
            pilot.press(KeyCode.ENTER);

            tui.awaitScreen("id or type is missing");
            assertThat(tui.text()).contains("Add an entity");
            assertThat(lastPost(tui).body()).isEqualTo("{\"type\": \"Server\"}");
        }
    }

    @Test
    void an_added_entity_names_its_batch() throws Exception {
        ApiStub stub =
                PilotHarness.stub(contract("entity-answer.json"))
                        .answer("POST", "/api/v1/entities", 201, contract("write-answer.json"));
        try (PilotHarness tui = PilotHarness.on(stub)) {
            tui.awaitScreen("ornek-app-01  Server");
            Pilot pilot = tui.pilot();

            pilot.press('+');
            "Server".chars().forEach(c -> pilot.press((char) c));
            pilot.press(KeyCode.TAB);
            "ornek-app-01".chars().forEach(c -> pilot.press((char) c));
            pilot.press(KeyCode.ENTER);

            tui.awaitScreen("added entity ornek-app-01; batch 01KBTESTBATCH0000000000000Z");
        }
    }

    @Test
    void the_cypher_console_shows_the_table_and_a_guard_refusal() throws Exception {
        ApiStub stub =
                PilotHarness.stub(contract("entity-answer.json"))
                        .answer(
                                "POST",
                                "/api/v1/cypher",
                                400,
                                "{\"error\": \"only read-only Cypher is allowed\","
                                        + " \"hint\": \"Leave out CREATE, MERGE, SET, DELETE.\"}");
        try (PilotHarness tui = PilotHarness.on(stub)) {
            tui.awaitScreen("ornek-app-01  Server");
            Pilot pilot = tui.pilot();

            pilot.press('Q');
            "CREATE (n)".chars().forEach(c -> pilot.press((char) c));
            pilot.press(KeyCode.ENTER);
            tui.awaitScreen("only read-only Cypher is allowed");
            assertThat(tui.text()).contains("[type: all]");

            stub.answer("POST", "/api/v1/cypher", 200, contract("cypher-answer.json"));
            pilot.press(KeyCode.ENTER);

            tui.awaitScreen("[cypher]");
            tui.awaitScreen("[22, 8080]");
            assertThat(tui.text()).contains("id").contains("ports").contains("truncated");
        }
    }

    @Test
    void the_secrets_screen_shows_names_and_placeholders_and_never_a_value() throws Exception {
        String secrets =
                "{\"secrets\": [{\"id\": \"ornek-lb/prod/panel-admin\", \"name\": \"panel-admin\","
                        + " \"env\": \"prod\", \"placeholder\": \"kb:secret/ornek-lb/prod/panel-admin\","
                        + " \"hasValue\": true, \"value\": \""
                        + FAKE_VALUE
                        + "\"}], \"more\": 0}";
        ApiStub stub =
                PilotHarness.stub(contract("entity-answer.json"))
                        .answer("GET", "/api/v1/secrets", 200, secrets);
        try (PilotHarness tui = PilotHarness.on(stub)) {
            tui.awaitScreen("ornek-app-01  Server");
            Pilot pilot = tui.pilot();

            pilot.press('S');
            tui.awaitScreen("kb:secret/ornek-lb/prod/panel-admin");
            pilot.press(KeyCode.ENTER);
            tui.awaitScreen("value on this machine");

            assertThat(tui.text()).doesNotContain(FAKE_VALUE);
            assertThat(tui.server().requests())
                    .extracting(ApiStub.Request::rawPath)
                    .noneMatch(path -> path.startsWith("/api/v1/secrets/"));
        }
    }

    /**
     * Line 4 of the contract record's detail is fact 01KBTESTFACT1: Cancel sends nothing, the
     * question's button closes that fact by its id.
     */
    @Test
    void minus_closes_the_fact_at_the_line_by_id_and_cancel_sends_nothing() throws Exception {
        String close = "/api/v1/facts/01KBTESTFACT1/close";
        ApiStub stub =
                PilotHarness.stub(contract("entity-answer.json"))
                        .answer("POST", close, 200, contract("edit-answer.json"));
        try (PilotHarness tui = PilotHarness.on(stub)) {
            tui.awaitScreen("ornek-app-01  Server");
            Pilot pilot = tui.pilot();
            tui.awaitScreen("192.0.2.21");
            pilot.press(KeyCode.ENTER);
            "jjjj".chars().forEach(c -> pilot.press((char) c));

            pilot.press('-');
            tui.awaitScreen("Close fact ip @prod = 192.0.2.21 of ornek-app-01?");
            pilot.press(KeyCode.ENTER);
            tui.await(() -> !tui.text().contains("[ Cancel ]"), "the question stayed open");
            assertThat(tui.server().requests())
                    .extracting(ApiStub.Request::method)
                    .doesNotContain("POST");

            pilot.press('-');
            tui.awaitScreen("[ Cancel ]");
            pilot.press(KeyCode.RIGHT);
            pilot.press(KeyCode.ENTER);

            tui.awaitScreen("closed fact ip of ornek-app-01; batch");
            assertThat(lastPost(tui).rawPath()).isEqualTo(close);
            assertThat(tui.server().requests())
                    .filteredOn(request -> request.method().equals("POST"))
                    .hasSize(1);
        }
    }

    private static ApiStub.Request lastPost(PilotHarness tui) {
        return tui.server().requests().stream()
                .filter(request -> request.method().equals("POST"))
                .reduce((first, last) -> last)
                .orElseThrow(() -> new AssertionError("no POST request"));
    }
}
