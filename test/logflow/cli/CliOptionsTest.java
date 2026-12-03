package logflow.cli;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CliOptionsTest {

    @Test
    void yalnizcaGirdiDosyasi() {
        CliOptions o = CliOptions.parse("data/access-small.log");
        assertEquals(Path.of("data/access-small.log"), o.input());
        assertNull(o.output());
        assertNull(o.minStatus());
        assertNull(o.pathPrefix());
        assertTrue(o.fields().isEmpty());
    }

    @Test
    void tumSecenekler() {
        CliOptions o = CliOptions.parse("in.log", "--min-status", "400", "--path-prefix", "/api",
                "--fields", "timestamp, clientIp,status", "--out", "out.txt",
                "--since", "2026-09-28T07:00:00Z", "--until", "2026-09-28T08:00:00Z");
        assertEquals(400, o.minStatus());
        assertEquals("/api", o.pathPrefix());
        assertEquals(List.of("timestamp", "clientIp", "status"), o.fields());
        assertEquals(Path.of("out.txt"), o.output());
        assertEquals(Instant.parse("2026-09-28T07:00:00Z"), o.since());
        assertEquals(Instant.parse("2026-09-28T08:00:00Z"), o.until());
    }

    @Test
    void seceneklerGirdidenOnceDeGelebilir() {
        assertEquals(Path.of("in.log"), CliOptions.parse("--min-status", "500", "in.log").input());
    }

    @Test
    void hataliGirdilerReddedilir() {
        assertThrows(IllegalArgumentException.class, CliOptions::parse);
        assertThrows(IllegalArgumentException.class, () -> CliOptions.parse("in.log", "--min-status"));
        assertThrows(IllegalArgumentException.class, () -> CliOptions.parse("in.log", "--min-status", "abc"));
        assertThrows(IllegalArgumentException.class, () -> CliOptions.parse("in.log", "--min-status", "42"));
        assertThrows(IllegalArgumentException.class, () -> CliOptions.parse("in.log", "--bilinmeyen", "x"));
        assertThrows(IllegalArgumentException.class, () -> CliOptions.parse("in.log", "--fields", " , "));
        assertThrows(IllegalArgumentException.class, () -> CliOptions.parse("in.log", "--since", "dün"));
        assertThrows(IllegalArgumentException.class, () -> CliOptions.parse("a.log", "b.log"));
        assertThrows(IllegalArgumentException.class, () -> CliOptions.parse("in.log",
                "--since", "2026-09-28T08:00:00Z", "--until", "2026-09-28T07:00:00Z"));
    }
}
