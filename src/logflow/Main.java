package logflow;

import logflow.cli.CliOptions;
import logflow.core.Pipeline;
import logflow.core.PipelineBuilder;
import logflow.core.PipelineException;
import logflow.core.Sink;
import logflow.io.ConsoleSink;
import logflow.io.FileLineSource;
import logflow.io.FileSink;
import logflow.model.LogRecord;
import logflow.stage.Filters;
import logflow.stage.ParserStage;
import logflow.stage.PredicateFilterStage;
import logflow.stage.ProjectionStage;

import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;

/** Yalnızca: argümanları oku, pipeline'ı kur, run() çağır, özeti yazdır. İş mantığı yok. */
public final class Main {

    public static void main(String[] args) {
        // 1) Argümanları oku
        CliOptions o;
        try {
            o = CliOptions.parse(args);
        } catch (IllegalArgumentException e) {
            System.err.println("Hata: " + e.getMessage());
            System.err.println(CliOptions.USAGE);
            System.exit(2);
            return;
        }

        // 2) Pipeline'ı kur
        ParserStage parser = new ParserStage();
        List<PredicateFilterStage> filters = new ArrayList<>();
        if (o.minStatus() != null) {
            filters.add(new PredicateFilterStage("min-status", Filters.minStatus(o.minStatus())));
        }
        if (o.pathPrefix() != null) {
            filters.add(new PredicateFilterStage("path-prefix", Filters.pathPrefix(o.pathPrefix())));
        }
        if (o.since() != null || o.until() != null) {
            filters.add(new PredicateFilterStage("zaman-aralığı", Filters.between(o.since(), o.until())));
        }

        PipelineBuilder<LogRecord> builder = PipelineBuilder.from(new FileLineSource(o.input())).via(parser);
        for (PredicateFilterStage f : filters) {
            builder = builder.via(f);
        }
        PipelineBuilder<?> last;
        try {
            last = o.fields().isEmpty() ? builder
                    : builder.via(new ProjectionStage(o.fields().toArray(String[]::new)));
        } catch (IllegalArgumentException e) {
            System.err.println("Hata: " + e.getMessage());
            System.exit(2);
            return;
        }

        Sink<Object> sink;
        LongSupplier written;
        if (o.output() == null) {
            ConsoleSink console = new ConsoleSink();
            sink = console;
            written = console::count;
        } else {
            FileSink file = new FileSink(o.output());
            sink = file;
            written = file::count;
        }
        Pipeline pipeline = last.to(sink);

        // 3) Çalıştır
        try {
            pipeline.run();
        } catch (UncheckedIOException | PipelineException e) {
            System.err.println("Hata: " + e.getMessage());
            System.exit(1);
        }

        // Özet
        for (PredicateFilterStage f : filters) {
            System.out.println("--- Filtre " + f.name() + ": " + f.evaluatedCount()
                    + " kayıt değerlendirildi, " + f.passedCount() + " geçti ---");
        }
        String target = o.output() == null ? "yazdırıldı" : o.output() + " dosyasına yazıldı";
        System.out.println("--- Özet: " + written.getAsLong() + " kayıt " + target + ", "
                + parser.skippedCount() + " hatalı satır atlandı ---");
    }
}
