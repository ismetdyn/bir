package io.github.ismetdyn.agentkb.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The long calls of kb tui (plan.md H8d): scan, sync, check, doctor and doc add, the last through
 * kb doc add's own upload.
 */
class MaintenanceApiTest {

    @TempDir Path dir;

    @Test
    void scan_sends_the_path_made_absolute_and_the_rest_go_where_the_cli_sends_them()
            throws IOException {
        try (ApiStub stub =
                new ApiStub()
                        .answer("POST", "/api/v1/scan", 200, contract("scan-answer.json"))
                        .answer("POST", "/api/v1/sync", 200, contract("sync-answer.json"))
                        .answer("GET", "/api/v1/check", 200, contract("check-answer.json"))
                        .answer("GET", "/api/v1/doctor", 200, contract("doctor-answer.json"))) {
            MaintenanceApi api = new MaintenanceApi(stub.url());

            api.scan("proje");
            assertThat(api.sync().pushed()).isTrue();
            assertThat(api.check().clean()).isFalse();
            assertThat(api.doctor().checks()).hasSize(5);

            assertThat(stub.requests().get(0).body())
                    .isEqualTo(
                            "{\"path\": "
                                    + RequestText.quote(
                                            Path.of("proje").toAbsolutePath().toString())
                                    + "}");
            assertThat(stub.requests())
                    .extracting(r -> r.method() + " " + r.rawPath())
                    .containsExactly(
                            "POST /api/v1/scan",
                            "POST /api/v1/sync",
                            "GET /api/v1/check",
                            "GET /api/v1/doctor");
        }
    }

    @Test
    void a_document_goes_through_the_resumable_upload_of_kb_doc_add() throws IOException {
        byte[] content = "ornek runbook\n".getBytes(StandardCharsets.UTF_8);
        Path file = Files.write(dir.resolve("runbook.md"), content);
        try (UploadStub server = new UploadStub()) {
            MaintenanceApi api = new MaintenanceApi(server.url());

            MaintenanceApi.AddedDocument added =
                    api.addDocument(file.toString(), "", "ornek-app-01");

            assertThat(added.created()).isTrue();
            assertThat(added.id()).isNotBlank();
            assertThat(added.compressed()).isFalse();
            assertThat(server.requests("PATCH")).hasSize(1);
            assertThat(server.requests("PATCH").get(0).body()).isEqualTo(content);
            assertThat(new String(server.requests("POST").get(0).body(), StandardCharsets.UTF_8))
                    .contains("\"name\": \"runbook.md\"")
                    .contains("\"about\": \"ornek-app-01\"");
        }
    }

    @Test
    void a_missing_file_is_refused_before_any_request() throws IOException {
        try (UploadStub server = new UploadStub()) {
            MaintenanceApi api = new MaintenanceApi(server.url());

            assertThatThrownBy(() -> api.addDocument(dir.resolve("none").toString(), "", ""))
                    .isInstanceOf(KbException.class)
                    .hasMessageStartingWith("no such file: ");
            assertThat(server.requests("PUT")).isEmpty();
        }
    }

    private static String contract(String file) throws IOException {
        return Files.readString(Path.of("..", "fixtures", "api", file), StandardCharsets.UTF_8);
    }
}
