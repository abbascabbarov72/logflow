package logflow;

import logflow.core.Pipeline;
import logflow.io.ConsoleSink;
import logflow.io.FileLineSource;

import java.nio.file.Path;

/** Yalnızca üç iş: argümanı oku, pipeline'ı kur, run() çağır. İş mantığı yok. */
public final class Main {

    public static void main(String[] args) {
        if (args.length != 1) {
            System.err.println("Kullanım: logflow <log-dosyası>");
            System.exit(2);
        }

        Pipeline pipeline = Pipeline
                .from(new FileLineSource(Path.of(args[0])))
                .to(new ConsoleSink());

        pipeline.run();
    }
}
