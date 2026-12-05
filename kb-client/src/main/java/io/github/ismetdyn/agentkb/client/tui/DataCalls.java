package io.github.ismetdyn.agentkb.client.tui;

import io.github.ismetdyn.agentkb.api.CypherAnswer;
import io.github.ismetdyn.agentkb.api.EditAnswer;
import io.github.ismetdyn.agentkb.api.WriteAnswer;
import io.github.ismetdyn.agentkb.client.KbApi;
import java.util.List;
import java.util.function.Supplier;

/**
 * The REST call of a data Intent (plan.md H8c: add an entity, close a fact or relation, the Cypher
 * query), made on TuiLoop's background thread; it returns what to tell TuiState on the render
 * thread.
 */
final class DataCalls {

    private DataCalls() {}

    /**
     * @throws io.github.ismetdyn.agentkb.client.KbException if the server refuses or cannot be
     *     reached; TuiLoop hands it to TuiState
     */
    static Supplier<List<Intent>> request(KbApi api, TuiState state, Intent.Data intent) {
        return switch (intent) {
            case Intent.AddEntity add -> {
                WriteAnswer answer = api.addEntity(add.type(), add.id());
                yield () -> state.written(intent, answer.batch(), answer.conflicts().size());
            }
            case Intent.CloseFact close -> {
                EditAnswer answer = api.closeFact(close.fact());
                yield () -> state.written(intent, answer.batch(), 0);
            }
            case Intent.CloseRelation close -> {
                EditAnswer answer = api.closeRelation(close.relation());
                yield () -> state.written(intent, answer.batch(), 0);
            }
            case Intent.Query query -> {
                CypherAnswer answer = api.cypher(query.query());
                yield () -> {
                    state.queried(query, answer);
                    return List.of();
                };
            }
        };
    }
}
