package logflow.plugins;

import logflow.config.Params;
import logflow.config.StageFactory;
import logflow.core.Stage;
import logflow.model.LogRecord;
import logflow.model.ProjectedRecord;
import logflow.stage.AggregateStage;

/** - type: aggregate  params: { groupBy: clientIp, sum: bytes }   (LogRecord → ProjectedRecord) */
public final class AggregateStageFactory implements StageFactory {

    @Override
    public String type() {
        return "aggregate";
    }

    @Override
    public Class<?> inputType() {
        return LogRecord.class;
    }

    @Override
    public Class<?> outputType() {
        return ProjectedRecord.class;
    }

    @Override
    public Stage<?, ?> create(Params params) {
        String groupBy = params.requireString("groupBy");
        String sum = params.requireString("sum");
        try {
            return new AggregateStage(groupBy, sum);
        } catch (IllegalArgumentException e) {
            throw params.error(e.getMessage());
        }
    }
}
