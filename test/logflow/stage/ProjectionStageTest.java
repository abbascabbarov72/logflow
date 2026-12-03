package logflow.stage;

import logflow.model.ProjectedRecord;
import logflow.testing.CollectingEmitter;
import org.junit.jupiter.api.Test;

import java.util.List;

import static logflow.testing.Records.kayit;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ProjectionStageTest {

    private static ProjectedRecord projekte(String... alanlar) {
        CollectingEmitter<ProjectedRecord> out = new CollectingEmitter<>();
        new ProjectionStage(alanlar).process(kayit(404, "/api/x"), out);
        return out.only();
    }

    @Test
    void yalnizcaSecilenAlanlarSecilenSiradaKalir() {
        ProjectedRecord p = projekte("status", "timestamp", "path");
        assertEquals(List.of("status", "timestamp", "path"), List.copyOf(p.fields().keySet()));
        assertEquals("404", p.get("status"));
        assertEquals("2026-09-28T07:00:00Z", p.get("timestamp"));
        assertEquals("/api/x", p.get("path"));
        assertEquals(null, p.get("clientIp"));
    }

    @Test
    void tumAlanlarDesteklenir() {
        ProjectedRecord p = projekte("timestamp", "clientIp", "method", "path", "status", "bytes", "userAgent");
        assertEquals(7, p.fields().size());
        assertEquals("192.0.2.1", p.get("clientIp"));
        assertEquals("GET", p.get("method"));
        assertEquals("100", p.get("bytes"));
    }

    @Test
    void tekSatirBicimiBoslukluDegeriTirnaklar() {
        assertEquals("status=404 userAgent=\"Mozilla/5.0 (X11; Linux x86_64)\"",
                projekte("status", "userAgent").toString());
    }

    @Test
    void bilinmeyenAlanReddedilir() {
        assertThrows(IllegalArgumentException.class, () -> new ProjectionStage("timestamp", "sifre"));
    }

    @Test
    void bosVeyaTekrarliAlanReddedilir() {
        assertThrows(IllegalArgumentException.class, ProjectionStage::new);
        assertThrows(IllegalArgumentException.class, () -> new ProjectionStage("path", "path"));
    }

    @Test
    void ciktiDegistirilemez() {
        ProjectedRecord p = projekte("path");
        assertThrows(UnsupportedOperationException.class, () -> p.fields().put("x", "y"));
    }
}
