package logflow.plugins;

import logflow.config.Params;
import logflow.config.StageFactory;
import logflow.core.Stage;
import logflow.model.LogRecord;
import logflow.stage.ParserStage;

import java.util.List;

/** - type: parse  params: { format: clf }   (String → LogRecord) */
public final class ParseStageFactory implements StageFactory {

    private static final List<String> FORMATS = List.of("clf", "combined");

    @Override
    public String type() {
        return "parse";
    }

    @Override
    public Class<?> inputType() {
        return String.class;
    }

    @Override
    public Class<?> outputType() {
        return LogRecord.class;
    }

    @Override
    public Stage<?, ?> create(Params params) {
        String format = params.optionalString("format", "clf");
        if (!FORMATS.contains(format)) {
            throw params.error("desteklenmeyen biçim '" + format + "' (desteklenen: " + String.join(", ", FORMATS) + ")");
        }
        return new ParserStage(); // CLF ayrıştırıcısı Combined uzantısını da tanır
    }
}
