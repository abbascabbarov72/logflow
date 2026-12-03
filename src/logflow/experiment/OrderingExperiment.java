package logflow.experiment;

import logflow.core.PipelineBuilder;
import logflow.core.Source;
import logflow.model.LogRecord;
import logflow.model.ProjectedRecord;
import logflow.stage.Filters;
import logflow.stage.ParserStage;
import logflow.stage.PredicateFilterStage;
import logflow.stage.ProjectionStage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * Bileşilebilirlik deneyi: aynı iki filtre iki farklı sırada çalıştırılır.
 * Beklenen: çıktılar birebir aynı, maliyet (koşul değerlendirme sayısı, süre) farklı.
 *
 * <pre>java -cp out logflow.experiment.OrderingExperiment data/access-small.log 5000</pre>
 */
public final class OrderingExperiment {

    private static final int WARMUP = 3;
    private static final int RUNS = 7;

    /** Bilerek pahalı bir koşul: user agent üzerinde düzenli ifade (bot tespiti). */
    private static final Pattern BOT = Pattern.compile(".*(?i:bot|crawl|spider|curl).*");

    public static void main(String[] args) throws IOException {
        Path file = Path.of(args.length > 0 ? args[0] : "data/access-small.log");
        int repeat = args.length > 1 ? Integer.parseInt(args[1]) : 5000;
        List<String> base = Files.readAllLines(file);
        List<String> lines = new ArrayList<>(base.size() * repeat);
        for (int i = 0; i < repeat; i++) {
            lines.addAll(base);
        }
        System.out.printf("Veri: %,d satır (%s x %d), %d ısınma + %d ölçüm turu%n%n",
                lines.size(), file, repeat, WARMUP, RUNS);

        Filter status = new Filter("status>=400", Filters.minStatus(400));
        Filter api = new Filter("path /api", Filters.pathPrefix("/api"));
        Filter bot = new Filter("bot regex", r -> BOT.matcher(r.userAgent()).matches());

        System.out.println("1) Tam pipeline (ham satır): Parser -> filtre -> filtre -> Projection");
        compare(() -> PipelineBuilder.from(source(lines)).via(new ParserStage()), status, api);

        // Ayrıştırma süresi baskın olduğu için filtrelerin kendi maliyetini ayrıca ölçüyoruz:
        // kayıtlar bir kez ayrıştırılır, sonra yalnızca filtre + projeksiyon çalıştırılır.
        List<LogRecord> parsed = new ArrayList<>();
        PipelineBuilder.from(source(lines)).via(new ParserStage()).to(parsed::add).run();

        System.out.println();
        System.out.println("2) Önceden ayrıştırılmış kayıtlar, iki ucuz filtre");
        compare(() -> PipelineBuilder.from(source(parsed)), status, api);

        System.out.println();
        System.out.println("3) Önceden ayrıştırılmış kayıtlar, ucuz filtre + pahalı (regex) filtre");
        compare(() -> PipelineBuilder.from(source(parsed)), status, bot);
    }

    private record Filter(String name, Predicate<LogRecord> predicate) {}

    private record Result(List<ProjectedRecord> output, long firstEvaluated, long secondEvaluated) {}

    private static void compare(Supplier<PipelineBuilder<LogRecord>> start, Filter x, Filter y) {
        Result a = measure("A: " + x.name() + " -> " + y.name(), () -> run(start.get(), x, y));
        Result b = measure("B: " + y.name() + " -> " + x.name(), () -> run(start.get(), y, x));
        System.out.println("   Çıktılar aynı mı? " + (a.output().equals(b.output()) ? "EVET" : "HAYIR")
                + " (" + a.output().size() + " kayıt)");
    }

    private static Result measure(String label, Supplier<Result> run) {
        long[] times = new long[RUNS];
        Result last = null;
        for (int i = 0; i < WARMUP + RUNS; i++) {
            long t0 = System.nanoTime();
            last = run.get();
            long ms = (System.nanoTime() - t0) / 1_000_000;
            if (i >= WARMUP) {
                times[i - WARMUP] = ms;
            }
        }
        Arrays.sort(times);
        System.out.printf("   %-28s | 1. filtre: %,9d | 2. filtre: %,9d | toplam değerlendirme: %,9d | medyan: %5d ms%n",
                label, last.firstEvaluated(), last.secondEvaluated(),
                last.firstEvaluated() + last.secondEvaluated(), times[RUNS / 2]);
        return last;
    }

    private static Result run(PipelineBuilder<LogRecord> start, Filter x, Filter y) {
        PredicateFilterStage first = new PredicateFilterStage(x.name(), x.predicate());
        PredicateFilterStage second = new PredicateFilterStage(y.name(), y.predicate());
        List<ProjectedRecord> output = new ArrayList<>();
        start.via(first)
                .via(second)
                .via(new ProjectionStage("timestamp", "clientIp", "status", "path"))
                .to(output::add)
                .run();
        return new Result(output, first.evaluatedCount(), second.evaluatedCount());
    }

    private static <T> Source<T> source(List<T> items) {
        return out -> items.forEach(out::emit);
    }
}
