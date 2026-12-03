package logflow.plugins;

import logflow.config.Params;
import logflow.config.StageFactory;
import logflow.core.Stage;
import logflow.model.LogRecord;
import logflow.model.ProjectedRecord;
import logflow.stage.ProjectionStage;

/** - type: project  params: { fields: [timestamp, clientIp, status, path] }   (LogRecord → ProjectedRecord) */
public final class ProjectStageFactory implements StageFactory {

    @Override
    public String type() {
        return "project";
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
        try {
            return new ProjectionStage(params.requireStringList("fields").toArray(String[]::new));
        } catch (IllegalArgumentException e) {
            throw params.error(e.getMessage());
        }
    }
}
