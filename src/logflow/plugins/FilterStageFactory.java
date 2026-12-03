package logflow.plugins;

import logflow.config.Params;
import logflow.config.StageFactory;
import logflow.core.Stage;
import logflow.model.LogRecord;
import logflow.stage.FieldPredicates;
import logflow.stage.PredicateFilterStage;

/** - type: filter  params: { field: status, op: ">=", value: 400 }   (LogRecord → LogRecord) */
public final class FilterStageFactory implements StageFactory {

    @Override
    public String type() {
        return "filter";
    }

    @Override
    public Class<?> inputType() {
        return LogRecord.class;
    }

    @Override
    public Class<?> outputType() {
        return LogRecord.class;
    }

    @Override
    public Stage<?, ?> create(Params params) {
        String field = params.requireString("field");
        String op = params.requireString("op");
        Object value = params.requireValue("value");
        try {
            return new PredicateFilterStage(field + " " + op + " " + value, FieldPredicates.of(field, op, value));
        } catch (IllegalArgumentException e) {
            throw params.error(e.getMessage());
        }
    }
}
