package io.github.ismetdyn.agentkb.client.tui;

import static io.github.ismetdyn.agentkb.client.tui.TuiSamples.contract;
import static org.assertj.core.api.Assertions.assertThat;

import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.pilot.Pilot;
import io.github.ismetdyn.agentkb.client.ApiStub;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The documents and maintenance screens of plan.md H8d end to end under TamboUI's Pilot: a long
 * call runs on its own thread, so the screens keep answering while it waits; a document is added
 * through kb doc add's upload.
 */
class MaintenancePilotTest {

    private static final String SYNC = "/api/v1/sync";

    @TempDir Path dir;

    private static ApiStub stub() throws Exception {
        return PilotHarness.stub(contract("entity-answer.json"))
                .answer("GET", "/api/v1/documents", 200, contract("document-list-answer.json"))
                .answer(
                        "GET",
                        "/api/v1/documents/doc%3A0a1b2c3d4e5f",
                        200,
                        contract("document-answer.json"))
                .answer("POST", "/api/v1/sync", 200, contract("sync-answer.json"))
                .answer("GET", "/api/v1/doctor", 200, contract("doctor-answer.json"))
                .answer("GET", "/api/v1/check", 200, contract("check-answer.json"));
    }

    /**
     * The sync's answer is held until the test lets it go, so "still running" is a fact, not a race
     * with a delay: the documents load meanwhile, a check sent behind it waits and says so.
     */
    @Test
    void the_screens_keep_answering_while_a_sync_runs() throws Exception {
        ApiStub stub = stub();
        CountDownLatch sync = stub.hold("POST", SYNC);
        try (PilotHarness tui = PilotHarness.on(stub)) {
            tui.awaitScreen("ornek-app-01  Server");
            Pilot pilot = tui.pilot();

            pilot.press('m');
            tui.awaitScreen("[maintenance]");
            pilot.press('2');
            tui.awaitScreen("[ Cancel ]");
            pilot.press(KeyCode.RIGHT);
            pilot.press(KeyCode.ENTER);
            tui.await(() -> stub.received("POST", SYNC), "no sync request");
            tui.awaitScreen("2 sync  running…");

            pilot.press('D');
            tui.awaitScreen("zz-big.bin");
            assertThat(tui.text()).doesNotContain("pushed to the remote");

            pilot.press('m');
            pilot.press('3');
            tui.awaitScreen("3 check  waiting…");
            assertThat(tui.text()).contains("2 sync  running…");
            assertThat(stub.received("GET", "/api/v1/check")).isFalse();

            sync.countDown();
            tui.awaitScreen("2 sync  done");
            tui.awaitScreen("orphan-edge 01KBTESTEDGE");
            tui.awaitScreen("3 check  done");
        } finally {
            sync.countDown();
        }
    }

    /** Closing kb tui while a job's call waits ends the call's thread; nothing is left behind. */
    @Test
    void closing_while_a_job_runs_leaves_no_thread() throws Exception {
        ApiStub stub = stub();
        CountDownLatch sync = stub.hold("POST", SYNC);
        try (PilotHarness tui = PilotHarness.on(stub)) {
            tui.awaitScreen("ornek-app-01  Server");
            Pilot pilot = tui.pilot();
            pilot.press('m');
            pilot.press('2');
            tui.awaitScreen("[ Cancel ]");
            pilot.press(KeyCode.RIGHT);
            pilot.press(KeyCode.ENTER);
            tui.await(() -> stub.received("POST", SYNC), "no sync request");
            assertThat(callThreads()).isNotEmpty();

            tui.closeLoop();

            tui.await(
                    () -> callThreads().isEmpty(),
                    "a call thread outlived close: " + callThreads());
        } finally {
            sync.countDown();
        }
    }

    /** The live threads of TuiLoop's calls. */
    private static List<String> callThreads() {
        return Thread.getAllStackTraces().keySet().stream()
                .filter(Thread::isAlive)
                .map(Thread::getName)
                .filter(name -> name.equals("kb-tui-rest") || name.equals("kb-tui-slow"))
                .toList();
    }

    @Test
    void doctor_and_check_show_their_findings() throws Exception {
        try (PilotHarness tui = PilotHarness.on(stub())) {
            tui.awaitScreen("ornek-app-01  Server");
            Pilot pilot = tui.pilot();

            pilot.press('m');
            pilot.press('4');
            tui.awaitScreen("git-lfs  fail  Install git-lfs");

            pilot.press('3');
            tui.awaitScreen("orphan-edge 01KBTESTEDGE");
            assertThat(tui.text()).contains("2 problems");
        }
    }

    @Test
    void a_file_is_added_through_the_upload_and_the_list_comes_again() throws Exception {
        byte[] content = "ornek runbook\n".getBytes(StandardCharsets.UTF_8);
        Path file = Files.write(dir.resolve("runbook.md"), content);
        String upload =
                "/api/v1/uploads/"
                        + HexFormat.of()
                                .formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        ApiStub stub =
                stub().answer("PUT", upload, 200, "{}", Map.of("Upload-Offset", "0"))
                        .answer(
                                "PATCH",
                                upload,
                                204,
                                "",
                                Map.of("Upload-Offset", Integer.toString(content.length)))
                        .answer("POST", "/api/v1/documents", 201, contract("document-answer.json"));
        try (PilotHarness tui = PilotHarness.on(stub)) {
            tui.awaitScreen("ornek-app-01  Server");
            Pilot pilot = tui.pilot();

            pilot.press('D');
            tui.awaitScreen("zz-big.bin");
            tui.awaitScreen("about: ornek-proje, ornek-app-01");
            pilot.press('i');
            file.toString().chars().forEach(c -> pilot.press((char) c));
            pilot.press(KeyCode.ENTER);

            tui.awaitScreen("added doc:ded48257b6f3");
            assertThat(
                            tui.server().requests().stream()
                                    .filter(r -> r.method().equals("PATCH"))
                                    .map(r -> r.bytes().length))
                    .containsExactly(content.length);
        }
    }
}
