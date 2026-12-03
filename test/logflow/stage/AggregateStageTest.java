package logflow.stage;

import logflow.model.LogRecord;
import logflow.model.ProjectedRecord;
import logflow.testing.CollectingEmitter;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AggregateStageTest {

    private static LogRecord istek(String ip, long bytes) {
        return new LogRecord(Instant.EPOCH, ip, "GET", "/", 200, bytes, "ua", Map.of(), "raw");
    }

    @Test
    void processHicbirSeyYaymazFlushToplamlariBuyuktenKucugeYayar() {
        AggregateStage s = new AggregateStage("clientIp", "bytes");
        CollectingEmitter<ProjectedRecord> out = new CollectingEmitter<>();
        s.process(istek("10.0.0.1", 100), out);
        s.process(istek("10.0.0.2", 500), out);
        s.process(istek("10.0.0.1", 300), out);
        s.process(istek("10.0.0.3", 400), out);
        assertEquals(0, out.size());

        s.flush(out);
        assertEquals(List.of(
                "clientIp=10.0.0.2 requests=1 bytes=500",
                "clientIp=10.0.0.1 requests=2 bytes=400",
                "clientIp=10.0.0.3 requests=1 bytes=400"),
                out.items().stream().map(ProjectedRecord::toString).toList());
        assertEquals("toplama: 3 farklı clientIp değeri", s.summary());
    }

    @Test
    void sumSayisalAlanOlmali() {
        assertThrows(IllegalArgumentException.class, () -> new AggregateStage("clientIp", "path"));
        assertThrows(IllegalArgumentException.class, () -> new AggregateStage("renk", "bytes"));
    }
}
