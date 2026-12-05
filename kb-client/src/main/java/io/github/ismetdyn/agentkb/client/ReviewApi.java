package io.github.ismetdyn.agentkb.client;

import io.github.ismetdyn.agentkb.api.ActivityAnswer;
import io.github.ismetdyn.agentkb.api.BatchAnswer;
import io.github.ismetdyn.agentkb.api.ConflictsAnswer;
import io.github.ismetdyn.agentkb.api.EditAnswer;
import io.github.ismetdyn.agentkb.api.ProposalsAnswer;
import io.github.ismetdyn.agentkb.api.RevertAnswer;
import io.github.ismetdyn.agentkb.api.SearchAnswer;
import java.time.Duration;
import org.jspecify.annotations.Nullable;

/**
 * The REST calls of the review screens of {@code kb tui} (docs/CLIENTS.md §1, §3): conflicts,
 * proposals, activity with revert, and stale with verify, as kb-api records. As KbApi: every call
 * goes through JsonApi, so its text comes back without control characters and a refusal is a
 * KbException with the server's error and hint; no call reaches a secret value (invariant 2).
 */
public final class ReviewApi {

    private static final String PROPOSALS = "/api/v1/proposals/";

    private final JsonApi api;

    /**
     * The server at {@code base}; a call that takes longer than {@code timeout} fails.
     *
     * @throws KbException if {@code base} does not name this machine, as for AGENTKB_URL
     */
    public ReviewApi(String base, Duration timeout) {
        this.api = new JsonApi(SecretApi.loopbackBase(base), timeout, null);
    }

    /** The server of {@code AGENTKB_URL}, which must name this machine (SecretApi.serverUrl). */
    public ReviewApi(Duration timeout) {
        this(SecretApi.serverUrl(), timeout);
    }

    /**
     * "doğruladım": only the fact id goes; the server writes the value it stores again as user
     * (ADR-0025 decision 19), so no value kb shows cleaned is ever sent back.
     */
    public EditAnswer verify(String fact) {
        return Json.toRecord(
                api.post("/api/v1/facts/" + RequestText.segment(fact) + "/verify", "{}"),
                EditAnswer.class);
    }

    public ConflictsAnswer conflicts(int limit) {
        return Json.toRecord(
                api.get(RequestText.query("/api/v1/conflicts", "limit", limit)),
                ConflictsAnswer.class);
    }

    /** {@code resolution} is accept-new or keep-old; the server refuses anything else. */
    public EditAnswer resolve(String conflict, String resolution) {
        return Json.toRecord(
                api.post(
                        "/api/v1/conflicts/" + RequestText.segment(conflict) + "/resolve",
                        "{\"resolution\": " + RequestText.quote(resolution) + "}"),
                EditAnswer.class);
    }

    public ProposalsAnswer proposals(int limit) {
        return Json.toRecord(
                api.get(RequestText.query("/api/v1/proposals", "limit", limit)),
                ProposalsAnswer.class);
    }

    public EditAnswer accept(String proposal) {
        return Json.toRecord(
                api.post(PROPOSALS + RequestText.segment(proposal) + "/accept", "{}"),
                EditAnswer.class);
    }

    /** {@code note}, if given, is kept with the proposal (ADR-0025 decision 18). */
    public EditAnswer reject(String proposal, @Nullable String note) {
        return Json.toRecord(
                api.post(
                        PROPOSALS + RequestText.segment(proposal) + "/reject",
                        note == null ? "{}" : "{\"note\": " + RequestText.quote(note) + "}"),
                EditAnswer.class);
    }

    /** The latest batches, of {@code source} and since {@code since} if given. */
    public ActivityAnswer activity(@Nullable String source, @Nullable String since, int limit) {
        return Json.toRecord(
                api.get(
                        RequestText.query(
                                "/api/v1/activity",
                                "source",
                                source,
                                "since",
                                since,
                                "limit",
                                limit)),
                ActivityAnswer.class);
    }

    /** One batch: its changes and whether {@code kb revert --batch} would undo it now. */
    public BatchAnswer batch(String batch, int limit) {
        return Json.toRecord(
                api.get(
                        RequestText.query(
                                "/api/v1/activity/" + RequestText.segment(batch), "limit", limit)),
                BatchAnswer.class);
    }

    public RevertAnswer revert(String batch) {
        return Json.toRecord(
                api.post("/api/v1/revert", "{\"batch\": " + RequestText.quote(batch) + "}"),
                RevertAnswer.class);
    }

    /** The facts to check again, as search hits ({@code GET /stale}, the server's age). */
    public SearchAnswer stale(int limit) {
        return Json.toRecord(
                api.get(RequestText.query("/api/v1/stale", "limit", limit)), SearchAnswer.class);
    }
}
