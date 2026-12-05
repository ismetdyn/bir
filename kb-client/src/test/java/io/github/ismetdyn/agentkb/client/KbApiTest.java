package io.github.ismetdyn.agentkb.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.ismetdyn.agentkb.api.CypherAnswer;
import java.io.IOException;
import org.junit.jupiter.api.Test;

/** KbApi takes only this machine (review 5), as AGENTKB_URL does, whatever the caller passes. */
class KbApiTest {

    @Test
    void a_server_on_another_machine_is_refused() {
        assertThatThrownBy(() -> new KbApi("http://192.0.2.10:7411", KbApi.INTERACTIVE))
                .isInstanceOf(KbException.class)
                .hasMessageContaining("must name this machine");
        assertThatThrownBy(() -> new KbApi("http://example.org", KbApi.INTERACTIVE))
                .isInstanceOf(KbException.class);
    }

    @Test
    void a_stub_on_loopback_is_taken() throws IOException {
        try (ApiStub stub = new ApiStub().answer("GET", "/api/v1/schema", 200, "{}")) {
            KbApi api = new KbApi(stub.url() + "/", KbApi.INTERACTIVE);

            assertThatThrownBy(api::schema).isInstanceOf(KbException.class);
            assertThat(stub.requests())
                    .extracting(ApiStub.Request::rawPath)
                    .containsExactly("/api/v1/schema");
        }
    }

    @Test
    void documents_are_listed_and_one_is_read_by_id() throws IOException {
        String document =
                "{\"id\": \"doc:1\", \"name\": \"a.md\", \"sha256\": null, \"mime\": null,"
                        + " \"size\": null, \"origin\": null, \"addedAt\": null, \"path\": null,"
                        + " \"about\": []}";
        try (ApiStub stub =
                new ApiStub()
                        .answer(
                                "GET",
                                "/api/v1/documents",
                                200,
                                "{\"documents\": [" + document + "], \"more\": true}")
                        .answer("GET", "/api/v1/documents/doc%3A1", 200, document)) {
            KbApi api = new KbApi(stub.url(), KbApi.INTERACTIVE);

            assertThat(api.documents(500).more()).isTrue();
            assertThat(api.document("doc:1").name()).isEqualTo("a.md");

            assertThat(stub.requests().get(0).rawQuery()).isEqualTo("limit=500");
        }
    }

    /**
     * A column name is a value of the answer's {@code columns} list, so ServerText cleans it like a
     * cell: an escape sequence cannot reach the Cypher screen.
     */
    @Test
    void a_cypher_column_name_comes_without_control_characters() throws IOException {
        try (ApiStub stub =
                new ApiStub()
                        .answer(
                                "POST",
                                "/api/v1/cypher",
                                200,
                                "{\"columns\": [\"\\u001b[2Jid\\u202e\"],"
                                        + " \"rows\": [{\"cells\": [\"a\\u001b]0;x\\u0007\"]}],"
                                        + " \"truncated\": false}")) {
            CypherAnswer answer = new KbApi(stub.url(), KbApi.INTERACTIVE).cypher("RETURN 1");

            assertThat(answer.columns()).containsExactly("[2Jid");
            assertThat(answer.rows().get(0).cells()).containsExactly("a]0;x");
        }
    }

    /** kb tui's add form: a blank field is not sent, so the server names what is missing. */
    @Test
    void a_new_entity_sends_only_the_fields_typed() throws IOException {
        String written =
                "{\"entity\": \"x\", \"created\": true, \"batch\": \"B1\", \"added\": [],"
                        + " \"refreshed\": [], \"closed\": [], \"conflicts\": []}";
        try (ApiStub stub = new ApiStub().answer("POST", "/api/v1/entities", 201, written)) {
            KbApi api = new KbApi(stub.url(), KbApi.INTERACTIVE);

            assertThat(api.addEntity("Server", "ornek-app-02").created()).isTrue();
            api.addEntity(" ", "ornek-app-03");

            assertThat(stub.requests())
                    .extracting(ApiStub.Request::body)
                    .containsExactly(
                            "{\"id\": \"ornek-app-02\", \"type\": \"Server\"}",
                            "{\"id\": \"ornek-app-03\"}");
        }
    }

    @Test
    void closes_go_to_the_fact_and_the_relation_by_id() throws IOException {
        String edit = "{\"batch\": \"B1\"}";
        try (ApiStub stub =
                new ApiStub()
                        .answer("POST", "/api/v1/facts/F%2F1/close", 200, edit)
                        .answer("POST", "/api/v1/relations/R1/close", 200, edit)) {
            KbApi api = new KbApi(stub.url(), KbApi.INTERACTIVE);

            assertThat(api.closeFact("F/1").batch()).isEqualTo("B1");
            assertThat(api.closeRelation("R1").batch()).isEqualTo("B1");

            assertThat(stub.requests())
                    .extracting(ApiStub.Request::rawPath)
                    .containsExactly("/api/v1/facts/F%2F1/close", "/api/v1/relations/R1/close");
        }
    }

    @Test
    void cypher_posts_the_query_and_secrets_ask_for_names_only() throws IOException {
        try (ApiStub stub =
                new ApiStub()
                        .answer(
                                "POST",
                                "/api/v1/cypher",
                                200,
                                "{\"columns\": [\"id\"], \"rows\": [], \"truncated\": false}")
                        .answer("GET", "/api/v1/secrets", 200, "{\"secrets\": [], \"more\": 0}")) {
            KbApi api = new KbApi(stub.url(), KbApi.INTERACTIVE);

            assertThat(api.cypher("MATCH (e) RETURN e.id").columns()).containsExactly("id");
            assertThat(api.secrets(500).secrets()).isEmpty();

            assertThat(stub.requests().get(0).body())
                    .isEqualTo("{\"query\": \"MATCH (e) RETURN e.id\"}");
            assertThat(stub.requests().get(1).rawQuery()).isEqualTo("limit=500");
        }
    }
}
