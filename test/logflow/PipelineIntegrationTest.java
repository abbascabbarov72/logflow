package logflow;

import logflow.core.ErrorPolicy;
import logflow.core.Pipeline;
import logflow.core.PipelineBuilder;
import logflow.core.RunSummary;
import logflow.io.FileLineSource;
import logflow.io.FileSink;
import logflow.stage.Filters;
import logflow.stage.ParserStage;
import logflow.stage.PredicateFilterStage;
import logflow.stage.ProjectionStage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Küçük bir fixture üzerinde 3 aşamalı pipeline: Parser -> Filtre -> Projeksiyon -> FileSink. */
class PipelineIntegrationTest {

    private static final Path FIXTURE = Path.of("test/fixtures/access-mini.log");

    @TempDir
    Path dir;

    @Test
    void ayristirFiltreleProjekteEtVeDosyayaYaz() throws IOException {
        Path out = dir.resolve("hatalar.txt");
        Pipeline p = PipelineBuilder.from(new FileLineSource(FIXTURE))
                .via("parse", new ParserStage(), ErrorPolicy.skip())
                .via(new PredicateFilterStage(r -> r.status() >= 400))
                .via(new ProjectionStage("timestamp", "clientIp", "status", "path"))
                .to(new FileSink(out));
        RunSummary s = p.run();

        assertEquals(List.of(
                "timestamp=2026-09-28T07:00:02Z clientIp=192.0.2.2 status=404 path=/api/items/7",
                "timestamp=2026-09-28T07:00:04Z clientIp=192.0.2.4 status=401 path=/login",
                "timestamp=2026-09-28T07:00:05Z clientIp=192.0.2.5 status=500 path=/api/orders"),
                Files.readAllLines(out));
        assertEquals(1, s.component("parse").skipped());
        assertEquals(7, s.recordsRead());
        assertEquals(3, s.written());
        assertTrue(s.reconciles());
    }

    @Test
    void ikiFiltreninSirasiSonucuDegistirmez() throws IOException {
        Path a = dir.resolve("a.txt");
        Path b = dir.resolve("b.txt");

        PipelineBuilder.from(new FileLineSource(FIXTURE)).via(new ParserStage(), ErrorPolicy.skip())
                .via(new PredicateFilterStage(Filters.minStatus(400)))
                .via(new PredicateFilterStage(Filters.pathPrefix("/api")))
                .via(new ProjectionStage("status", "path"))
                .to(new FileSink(a)).run();
        PipelineBuilder.from(new FileLineSource(FIXTURE)).via(new ParserStage(), ErrorPolicy.skip())
                .via(new PredicateFilterStage(Filters.pathPrefix("/api")))
                .via(new PredicateFilterStage(Filters.minStatus(400)))
                .via(new ProjectionStage("status", "path"))
                .to(new FileSink(b)).run();

        assertEquals(List.of("status=404 path=/api/items/7", "status=500 path=/api/orders"),
                Files.readAllLines(a));
        assertEquals(Files.readAllLines(a), Files.readAllLines(b));
    }
}
