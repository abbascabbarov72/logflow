package logflow.io;

import logflow.core.PipelineException;
import logflow.testing.CollectingEmitter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Kirli girdiye karşı kaynak: kodlama hataları, aşırı uzun satır, BOM, CRLF, yorumlar, boş dosya. */
class FileLineSourceTest {

    @TempDir
    Path dir;

    private final CollectingEmitter<String> out = new CollectingEmitter<>();
    private final List<String> raws = new ArrayList<>();
    private final List<String> reasons = new ArrayList<>();

    private Path dosya(byte[] bytes) throws IOException {
        return Files.write(dir.resolve("girdi.log"), bytes);
    }

    private Path dosya(String text) throws IOException {
        return dosya(text.getBytes(StandardCharsets.UTF_8));
    }

    private FileLineSource oku(FileLineSource s) {
        s.produce(out, (raw, cause) -> {
            raws.add(raw);
            reasons.add(cause.getMessage());
        });
        return s;
    }

    @Test
    void satirlariOkurCrlfVeSonNewlineOlmayanSatir() throws IOException {
        FileLineSource s = oku(new FileLineSource(dosya("a\r\nb\nc")));
        assertEquals(List.of("a", "b", "c"), out.items());
        assertEquals(3, s.lineCount());
    }

    @Test
    void bosVeYorumSatirlariVeriSayilmaz() throws IOException {
        FileLineSource s = oku(new FileLineSource(dosya("# başlık\n\n  \na\n  # girintili yorum\nb\n")));
        assertEquals(List.of("a", "b"), out.items());
        assertEquals(6, s.lineCount());
        assertEquals(4, s.ignoredCount());
        assertTrue(raws.isEmpty());
    }

    @Test
    void yorumOnekiKapatilabilir() throws IOException {
        oku(new FileLineSource(dosya("#a\nb\n"), 100, ""));
        assertEquals(List.of("#a", "b"), out.items());
    }

    @Test
    void utf8BomAtlanirTurkceKarakterlerKorunur() throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        b.write(new byte[] {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF});
        b.write("ilk satır ğüşıöç\nikinci\n".getBytes(StandardCharsets.UTF_8));
        oku(new FileLineSource(dosya(b.toByteArray())));
        assertEquals(List.of("ilk satır ğüşıöç", "ikinci"), out.items());
    }

    @Test
    void gecersizUtf8SatiriReddedilirDigerleriEtkilenmez() throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        b.write("iyi1\nab ".getBytes(StandardCharsets.UTF_8));
        b.write(new byte[] {(byte) 0xFF, (byte) 0xFE, (byte) 0xFA});
        b.write(" cd\niyi2\n".getBytes(StandardCharsets.UTF_8));
        FileLineSource s = oku(new FileLineSource(dosya(b.toByteArray())));

        assertEquals(List.of("iyi1", "iyi2"), out.items());
        assertEquals(List.of("ab \\xFF\\xFE\\xFA cd"), raws, "geçersiz baytlar görünür, U+FFFD ile sessizce bozulmaz");
        assertEquals("satır 2: geçersiz UTF-8 bayt dizisi (ilk bayt konumu 3; geçersiz baytlar: 0xFF 0xFE 0xFA)", reasons.get(0));
        assertEquals(1, s.rejectedCount());
    }

    @Test
    void yarimKalmisCokBaytliKarakterReddedilir() throws IOException {
        // "ş" = C5 9F; yalnızca C5 kalmış
        oku(new FileLineSource(dosya(new byte[] {'a', (byte) 0xC5, '\n', 'b', '\n'})));
        assertEquals(List.of("b"), out.items());
        assertEquals(List.of("a\\xC5"), raws);
    }

    @Test
    void cokUzunSatirSinirliBellekleReddedilir() throws IOException {
        String uzun = "X".repeat(102_400);
        FileLineSource s = oku(new FileLineSource(dosya("kisa\n" + uzun + "\nson\n"), 8192, "#"));
        assertEquals(List.of("kisa", "son"), out.items());
        assertEquals("satır 2: satır çok uzun (102400 bayt; sınır maxLineBytes=8192)", reasons.get(0));
        assertTrue(raws.get(0).startsWith("X".repeat(200) + "...[toplam 102400 bayt"), raws.get(0).substring(0, 60));
        assertTrue(raws.get(0).length() < 300, "dead-letter'a yalnızca kısa bir önizleme gitmeli");
        assertEquals(1, s.rejectedCount());
    }

    @Test
    void sinirdakiSatirKabulEdilirCrlfSayilmaz() throws IOException {
        String tam = "Y".repeat(10);
        oku(new FileLineSource(dosya(tam + "\r\n" + tam + "Z\r\n"), 10, "#"));
        assertEquals(List.of(tam), out.items());
        assertEquals(1, raws.size());
    }

    @Test
    void bosDosyaHicbirSeyUretmez() throws IOException {
        FileLineSource s = oku(new FileLineSource(dosya(new byte[0])));
        assertEquals(0, out.size());
        assertEquals(0, s.lineCount());
        assertTrue(raws.isEmpty());
    }

    @Test
    void dogrudanKullanimdaIlkRetteDurur() throws IOException {
        FileLineSource s = new FileLineSource(dosya(new byte[] {'a', '\n', (byte) 0xFF, '\n'}));
        PipelineException e = assertThrows(PipelineException.class, () -> s.produce(out));
        assertTrue(e.getMessage().contains("satır 2"), e.getMessage());
        assertEquals(List.of("a"), out.items());
    }

    @Test
    void okunamayanDosyaGcHatasidir() {
        FileLineSource s = new FileLineSource(dir.resolve("yok.log"));
        assertThrows(UncheckedIOException.class, () -> s.produce(out, (r, c) -> { }));
        assertThrows(IllegalArgumentException.class, () -> new FileLineSource(dir, 0, "#"));
    }

    @Test
    void tekrarOkumaSayaclariSifirlar() throws IOException {
        FileLineSource s = new FileLineSource(dosya("a\nb\n"));
        oku(s);
        oku(s);
        assertEquals(2, s.lineCount());
        assertTrue(s.summary().contains("2 satır okundu"), s.summary());
    }
}
