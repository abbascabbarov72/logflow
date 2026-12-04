package logflow.cli;

import logflow.config.LoadedPipeline;
import logflow.core.RunSummary;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Komut satırı yolu: bozuk satırlar atlanır ve sayılır, varsayılan doğrulama uygulanır. */
class CliPipelineTest {

    @TempDir
    Path dir;

    @Test
    void bayraklardanKurulanPipelineBozukSatirlariAtlarVeSayar() throws IOException {
        Path out = dir.resolve("cikti.txt");
        LoadedPipeline p = CliPipeline.assemble(CliOptions.parse(new String[] {
                "data/access-with-errors.log", "--min-status", "400", "--fields", "status,path", "--out", out.toString()}));
        RunSummary s = p.pipeline().run();

        assertEquals(List.of("status=404 path=/images/logo.png"), Files.readAllLines(out));
        assertEquals(List.of("parse", "validate", "min-status", "project"), p.pipeline().stageNames());
        assertEquals(9, s.recordsRead(), "10 satırdan biri boş: veri sayılmaz");
        assertEquals(3, s.component("parse").skipped());
        assertEquals(5, s.component("min-status").dropped());
        assertTrue(s.reconciles());
    }

    @Test
    void kirliDosyaKomutSatirindanDaCokmeden() {
        LoadedPipeline p = CliPipeline.assemble(CliOptions.parse(new String[] {
                "data/access-dirty.log", "--out", dir.resolve("x.txt").toString()}));
        RunSummary s = p.pipeline().run();
        // Varsayılan doğrulamada zaman kuralı yok: 1970 ve 2099 geçer, negatif bayt reddedilir
        assertEquals(5, s.written());
        assertEquals(2, s.source().skipped());
        assertEquals(2, s.component("parse").skipped());
        assertEquals(1, s.component("validate").skipped());
        assertTrue(s.reconciles());
    }
}
