package io.github.ismetdyn.agentkb.client;

import io.github.ismetdyn.agentkb.api.CheckAnswer;
import io.github.ismetdyn.agentkb.api.DoctorAnswer;
import io.github.ismetdyn.agentkb.api.ScanAnswer;
import io.github.ismetdyn.agentkb.api.SyncAnswer;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;

/**
 * The calls of kb tui that may take long (plan.md H8d): scan, sync, check, doctor and doc add, each
 * as its kb command makes it; doc add is kb doc add's own resumable upload. A call waits up to the
 * CLI's request timeout. As KbApi: a refusal is a KbException with the server's error and hint, and
 * no call reaches a secret value (invariant 2).
 */
public final class MaintenanceApi {

    /** What kb doc add prints: stored now or already, its id and path, and whether compressed. */
    public record AddedDocument(boolean created, String id, String path, boolean compressed) {}

    private final String base;
    private final JsonApi api;

    /**
     * The server at {@code base}.
     *
     * @throws KbException if {@code base} does not name this machine, as for AGENTKB_URL
     */
    public MaintenanceApi(String base) {
        this.base = SecretApi.loopbackBase(base);
        this.api = new JsonApi(this.base);
    }

    /** The server of {@code AGENTKB_URL}, which must name this machine (SecretApi.serverUrl). */
    public static MaintenanceApi fromEnvironment() {
        return new MaintenanceApi(SecretApi.serverUrl());
    }

    /** As kb scan: {@code path} is made absolute against the directory kb runs in. */
    public ScanAnswer scan(String path) {
        String absolute;
        try {
            absolute = Path.of(path).toAbsolutePath().toString();
        } catch (InvalidPathException e) {
            throw new KbException(
                    "not a valid path: " + AnswerText.oneLine((String) ServerText.printable(path)));
        }
        return Json.toRecord(
                api.post("/api/v1/scan", "{\"path\": " + RequestText.quote(absolute) + "}"),
                ScanAnswer.class);
    }

    public SyncAnswer sync() {
        return Json.toRecord(api.post("/api/v1/sync", "{}"), SyncAnswer.class);
    }

    public CheckAnswer check() {
        return Json.toRecord(api.get("/api/v1/check"), CheckAnswer.class);
    }

    public DoctorAnswer doctor() {
        return Json.toRecord(api.get("/api/v1/doctor"), DoctorAnswer.class);
    }

    /**
     * kb doc add {@code file} [--name] [--about]; a blank option is left out, as on the command
     * line.
     */
    public AddedDocument addDocument(String file, String name, String about) {
        DocCommands.Doc.Add add = new DocCommands.Doc.Add();
        add.file = file;
        add.name = name.isBlank() ? null : name;
        add.about = about.isBlank() ? null : about;
        return add.added(base);
    }
}
