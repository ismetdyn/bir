package io.github.ismetdyn.agentkb.server.write;

import io.github.ismetdyn.agentkb.core.Times;
import io.github.ismetdyn.agentkb.core.model.Fact;
import io.github.ismetdyn.agentkb.core.model.FactStatus;
import io.github.ismetdyn.agentkb.core.model.Source;
import io.github.ismetdyn.agentkb.core.secret.SecretPatterns;
import io.github.ismetdyn.agentkb.server.graph.RepoSchema;
import io.github.ismetdyn.agentkb.server.graph.Schema;
import io.github.ismetdyn.agentkb.server.graph.Schema.FactKey;
import io.github.ismetdyn.agentkb.server.write.GraphEdits.Resolution;
import io.github.ismetdyn.agentkb.server.write.WriteCheck.CheckedFact;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.neo4j.graphdb.Direction;
import org.neo4j.graphdb.Entity;
import org.neo4j.graphdb.Label;
import org.neo4j.graphdb.Node;
import org.neo4j.graphdb.Relationship;
import org.neo4j.graphdb.RelationshipType;
import org.neo4j.graphdb.ResourceIterator;

/**
 * The user's closes, verifies and conflict resolutions (ADR-0025 decisions 10-11 and 19). A close
 * only writes valid_to and closed_batch (closeByEdit); verify and accept-new go through the write
 * path as a user write of the stored value (FactWrites); accept-new's closes get closed_batch too.
 * Nothing is deleted and no valid_from moves (invariant 5).
 */
final class FactEdits {

    private static final Label FACT = Label.label("Fact");
    private static final Label ENTITY = Label.label("Entity");
    private static final RelationshipType HAS_FACT = RelationshipType.withName("HAS_FACT");
    private static final RelationshipType TARGET = RelationshipType.withName("TARGET");
    private static final String STATUS = "status";
    private static final String CONFLICT = "conflict";
    private static final String NO_FACT_HINT =
            "Give the id of an open fact as kb read <entity> lists it; a closed fact stays closed.";
    private static final String NO_RELATION_HINT =
            "Give the id of an open relation between two entities as kb read <entity> lists it.";

    private FactEdits() {}

    static void closeFact(GraphWrite graph, String id) {
        closeByEdit(graph, openFact(graph, id));
    }

    static void closeRelation(GraphWrite graph, String id) {
        Relationship relation = openRelation(graph, id);
        if (relation == null) {
            throw new WriteRejectedException("no open relation with this id", NO_RELATION_HINT);
        }
        closeByEdit(graph, relation);
    }

    /**
     * "doğruladım" (ADR-0022 decision 22): the stored value of an open fact written again as user,
     * never a value a client sends back. A conflict is resolve's, not this.
     */
    static void verify(GraphWrite graph, RepoSchema schema, String id) {
        Node fact = openFact(graph, id);
        if (CONFLICT.equals(fact.getProperty(STATUS, null))) {
            throw new WriteRejectedException(
                    "the fact waits as a conflict",
                    "Resolve it with kb resolve <id> accept-new|keep-old; kb conflicts lists it.");
        }
        writeAsUser(graph, schema.load(), fact);
    }

    static void resolve(GraphWrite graph, RepoSchema schema, String id, Resolution resolution) {
        Node waiting = openFact(graph, id);
        if (!CONFLICT.equals(waiting.getProperty(STATUS, null))) {
            throw new WriteRejectedException(
                    "the fact waits for nothing",
                    "Only a value waiting as a conflict is resolved; kb read <entity> marks it.");
        }
        if (resolution == Resolution.KEEP_OLD) {
            closeByEdit(graph, waiting);
        } else {
            acceptNew(graph, schema.load(), waiting);
        }
    }

    /**
     * The waiting value written again as the user's (ADR-0022 decision 23): the waiting and the
     * current fact close, one new current fact opens with the waiting valid_from.
     */
    private static void acceptNew(GraphWrite graph, Schema schema, Node waiting) {
        for (String closed : writeAsUser(graph, schema, waiting).closed) {
            graph.set(
                    graph.tx.findNode(FACT, GraphWrite.ID, closed),
                    GraphWrite.CLOSED_BATCH,
                    graph.batch);
        }
    }

    /**
     * The stored key, value, env and target of {@code stored} written as a user write; WritePolicy
     * decides as for any user write of that value. The value is checked as a new write's would be
     * (invariant 2), but not for its length: an imported value may be longer than a REST write.
     */
    private static FactWrites writeAsUser(GraphWrite graph, Schema schema, Node stored) {
        String value = (String) stored.getProperty("value");
        refuseAsUserValue(graph, value);
        Fact pending = FactWrites.fact(stored, value);
        Optional<FactKey> key =
                schema.factKeys().stream()
                        .filter(known -> known.key().equals(pending.key()))
                        .findFirst();
        boolean multi = key.map(FactKey::multi).orElse(false);
        boolean caseInsensitive = key.map(WriteCheck::isCaseInsensitive).orElse(false);
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        Fact incoming =
                new Fact(
                        Ulid.next(),
                        pending.key(),
                        pending.value(),
                        pending.env(),
                        Source.USER,
                        now,
                        now,
                        null,
                        FactStatus.OK,
                        null,
                        graph.batch);
        CheckedFact input =
                new CheckedFact(
                        pending.key(),
                        pending.value(),
                        pending.env(),
                        null,
                        multi,
                        caseInsensitive,
                        Source.USER);
        Relationship target = stored.getSingleRelationship(TARGET, Direction.OUTGOING);
        Node entity = stored.getSingleRelationship(HAS_FACT, Direction.INCOMING).getStartNode();
        FactWrites facts = new FactWrites(graph);
        facts.write(entity, input, incoming, target == null ? null : target.getEndNode());
        return facts;
    }

    /**
     * A value the user would now own: not one that looks like a secret or that a Secret holds on
     * this machine (SecretMask, as for every write), and not one with hidden characters (format or
     * control other than tab and line break), which the user should see and type again.
     */
    private static void refuseAsUserValue(GraphWrite graph, String value) {
        if (value.codePoints()
                .anyMatch(
                        c ->
                                (Character.getType(c) == Character.FORMAT
                                                || Character.getType(c) == Character.CONTROL)
                                        && c != '\t'
                                        && c != '\n')) {
            throw new WriteRejectedException(
                    "the value holds hidden characters",
                    "edit the value explicitly (kb fact set) — it contains hidden characters");
        }
        if (SecretPatterns.looksLikeSecret(value)) {
            throw new WriteRejectedException(
                    "the value looks like a secret value", WriteCheck.SECRET_HINT);
        }
        SecretWrite.refuseStoredValues(graph.tx, List.of(value));
    }

    /**
     * A close by a user edit (decision 10): valid_to at this edit, never before valid_from, and
     * closed_batch, so {@code kb revert} reopens it and WritePolicy knows the user closed it
     * (decision 16). The batch that opened the record stays.
     */
    private static void closeByEdit(GraphWrite graph, Entity record) {
        String now = Times.format(Instant.now());
        String from = (String) record.getProperty(GraphWrite.VALID_FROM, now);
        graph.set(record, GraphWrite.VALID_TO, from.compareTo(now) > 0 ? from : now);
        graph.set(record, GraphWrite.CLOSED_BATCH, graph.batch);
    }

    private static Node openFact(GraphWrite graph, @Nullable String id) {
        Node fact = WriteCheck.isBlank(id) ? null : graph.tx.findNode(FACT, GraphWrite.ID, id);
        if (fact == null || fact.hasProperty(GraphWrite.VALID_TO)) {
            throw new WriteRejectedException("no open fact with this id", NO_FACT_HINT);
        }
        return fact;
    }

    /**
     * A vocabulary relation (relations.yaml) between two entities, by its edge id; null if none.
     */
    private static @Nullable Relationship openRelation(GraphWrite graph, @Nullable String id) {
        if (WriteCheck.isBlank(id)) {
            return null;
        }
        for (RelationshipType type : graph.tx.getAllRelationshipTypesInUse()) {
            if (Schema.FIXED_EDGE_TYPES.contains(type.name())) {
                continue;
            }
            try (ResourceIterator<Relationship> edges =
                    graph.tx.findRelationships(type, GraphWrite.ID, id)) {
                while (edges.hasNext()) {
                    Relationship edge = edges.next();
                    if (!edge.hasProperty(GraphWrite.VALID_TO)
                            && edge.getStartNode().hasLabel(ENTITY)
                            && edge.getEndNode().hasLabel(ENTITY)) {
                        return edge;
                    }
                }
            }
        }
        return null;
    }
}
