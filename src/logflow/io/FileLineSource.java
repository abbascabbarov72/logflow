package logflow.io;

import logflow.core.Emitter;
import logflow.core.PipelineException;
import logflow.core.RecordRejects;
import logflow.core.Source;
import logflow.core.StageException;
import logflow.core.Summarizable;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CoderResult;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Bir metin dosyasını satır satır okur, her veri satırı için bir String yayar.
 *
 * <p>Kirli girdiye karşı dayanıklıdır (Artım 5):
 * <ul>
 *   <li>Baytlar satır satır ve KATI UTF-8 ile çözülür. Geçersiz bayt içeren satır sessizce
 *       bozulmaz (U+FFFD'ye çevrilmez); nedeni ve bayt konumuyla REDDEDİLİR. Diğer satırlar etkilenmez.</li>
 *   <li>{@code maxLineBytes}'ı aşan satır reddedilir. Bellek sınırlıdır: satırın yalnızca ilk
 *       {@code maxLineBytes} baytı tutulur, gerisi sayılıp geçilir (100 MB'lık tek satır da belleği şişirmez).</li>
 *   <li>Boş satırlar ve yorum satırları ({@code commentPrefix} ile başlayan) veri sayılmaz; ayrıca sayılır.</li>
 *   <li>Satır sonu {@code \n} ya da {@code \r\n}; dosya başındaki UTF-8 BOM atlanır; son satırda {@code \n} olmasa da okunur.</li>
 * </ul>
 * Reddedilen satıra ne olacağına kaynağın hata politikası karar verir (bkz. {@link RecordRejects}).
 */
public final class FileLineSource implements Source<String>, Summarizable {

    /** Apache'nin varsayılan istek satırı sınırı (LimitRequestLine 8190) ile aynı mertebede. */
    public static final int DEFAULT_MAX_LINE_BYTES = 8192;
    public static final String DEFAULT_COMMENT_PREFIX = "#";

    /** Reddedilen satırın tanılama için saklanan önizleme uzunluğu (bayt). */
    static final int PREVIEW_BYTES = 200;

    private final Path file;
    private final int maxLineBytes;
    private final String commentPrefix;
    private long lines;
    private long ignored;
    private long rejected;

    public FileLineSource(Path file) {
        this(file, DEFAULT_MAX_LINE_BYTES, DEFAULT_COMMENT_PREFIX);
    }

    /** @param commentPrefix null ya da boş ise yorum satırı kavramı yoktur */
    public FileLineSource(Path file, int maxLineBytes, String commentPrefix) {
        if (maxLineBytes < 1) {
            throw new IllegalArgumentException("maxLineBytes pozitif olmalı: " + maxLineBytes);
        }
        this.file = file;
        this.maxLineBytes = maxLineBytes;
        this.commentPrefix = commentPrefix == null || commentPrefix.isEmpty() ? null : commentPrefix;
    }

    /** Pipeline dışında doğrudan kullanım: reddedilen ilk satırda durur. */
    @Override
    public void produce(Emitter<String> out) {
        produce(out, (raw, cause) -> {
            throw new PipelineException(cause.getMessage(), cause);
        });
    }

    @Override
    public void produce(Emitter<String> out, RecordRejects rejects) {
        lines = 0;
        ignored = 0;
        rejected = 0;
        try (InputStream in = Files.newInputStream(file)) {
            LineBuffer buf = new LineBuffer(maxLineBytes);
            boolean first = true;
            byte[] chunk = new byte[1 << 16];
            int n;
            while ((n = in.read(chunk)) != -1) {
                for (int i = 0; i < n; i++) {
                    byte b = chunk[i];
                    if (b == '\n') {
                        emitLine(buf, first, out, rejects);
                        first = false;
                        buf.reset();
                    } else {
                        buf.add(b);
                    }
                }
            }
            if (buf.total > 0) {
                emitLine(buf, first, out, rejects);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Dosya okunamadı: " + file, e);
        }
    }

    private void emitLine(LineBuffer buf, boolean firstLine, Emitter<String> out, RecordRejects rejects) {
        lines++;
        long length = buf.total;
        int kept = buf.kept;
        if (length > 0 && buf.last == '\r') { // \r\n satır sonu
            length--;
            if (kept == length + 1) {
                kept--;
            }
        }
        int offset = 0;
        if (firstLine && kept >= 3 && (buf.data[0] & 0xff) == 0xEF && (buf.data[1] & 0xff) == 0xBB && (buf.data[2] & 0xff) == 0xBF) {
            offset = 3; // UTF-8 BOM
            length -= 3;
            kept -= 3;
        }

        if (length > maxLineBytes) {
            rejected++;
            String preview = Decoded.of(buf.data, offset, Math.min(kept, PREVIEW_BYTES)).text;
            rejects.reject(preview + "...[toplam " + length + " bayt, ilk " + Math.min(kept, PREVIEW_BYTES) + " bayt gösteriliyor]",
                    new StageException("satır " + lines + ": satır çok uzun (" + length + " bayt; sınır maxLineBytes=" + maxLineBytes + ")"));
            return;
        }

        Decoded d = Decoded.of(buf.data, offset, kept);
        if (d.firstBadOffset >= 0) {
            rejected++;
            rejects.reject(d.text, new StageException("satır " + lines + ": geçersiz UTF-8 bayt dizisi (ilk bayt konumu "
                    + d.firstBadOffset + "; geçersiz baytlar: " + d.firstBadBytes + ")"));
            return;
        }
        String line = d.text;
        if (line.isBlank() || (commentPrefix != null && line.stripLeading().startsWith(commentPrefix))) {
            ignored++;
            return;
        }
        out.emit(line);
    }

    /** Son okumada görülen fiziksel satır sayısı. */
    public long lineCount() {
        return lines;
    }

    /** Son okumada yok sayılan boş/yorum satırı sayısı. */
    public long ignoredCount() {
        return ignored;
    }

    /** Son okumada reddedilen (çözülemeyen ya da aşırı uzun) satır sayısı. */
    public long rejectedCount() {
        return rejected;
    }

    @Override
    public String summary() {
        return "kaynak " + file + ": " + lines + " satır okundu (" + ignored + " boş/yorum satırı yok sayıldı, "
                + rejected + " satır reddedildi)";
    }

    /** Bir satırın baytları; en fazla {@code limit} bayt saklanır, kalanı yalnızca sayılır. */
    private static final class LineBuffer {
        final byte[] data;
        int kept;
        long total;
        int last = -1;

        LineBuffer(int limit) {
            // \r ve BOM için küçük pay: sınırdaki satırın son \r'ı da tutulabilsin
            data = new byte[limit + 4];
        }

        void add(byte b) {
            if (kept < data.length) {
                data[kept++] = b;
            }
            total++;
            last = b & 0xff;
        }

        void reset() {
            kept = 0;
            total = 0;
            last = -1;
        }
    }

    /** Katı UTF-8 çözümü; geçersiz baytlar metinde {@code \xFF} biçiminde görünür. */
    static final class Decoded {
        static final int MAX_LISTED_BAD_BYTES = 8;

        final String text;
        final int firstBadOffset;
        final String firstBadBytes;

        private Decoded(String text, int firstBadOffset, String firstBadBytes) {
            this.text = text;
            this.firstBadOffset = firstBadOffset;
            this.firstBadBytes = firstBadBytes;
        }

        static Decoded of(byte[] data, int offset, int length) {
            CharsetDecoder dec = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT);
            ByteBuffer in = ByteBuffer.wrap(data, offset, length);
            CharBuffer out = CharBuffer.allocate(length + 1);
            StringBuilder text = new StringBuilder(length);
            int firstBad = -1;
            int badCount = 0;
            StringBuilder badBytes = new StringBuilder();
            while (true) {
                CoderResult r = dec.decode(in, out, true);
                out.flip();
                text.append(out);
                out.clear();
                if (r.isUnderflow()) {
                    r = dec.flush(out);
                    out.flip();
                    text.append(out);
                    break;
                }
                if (r.isOverflow()) {
                    continue;
                }
                // malformed / unmappable: baytları görünür biçimde yaz, sonra devam et
                if (firstBad < 0) {
                    firstBad = in.position() - offset;
                }
                for (int i = 0; i < r.length(); i++) {
                    int v = in.get() & 0xff;
                    text.append(String.format(Locale.ROOT, "\\x%02X", v));
                    badCount++;
                    if (badCount <= MAX_LISTED_BAD_BYTES) {
                        badBytes.append(badBytes.length() == 0 ? "" : " ").append(String.format(Locale.ROOT, "0x%02X", v));
                    }
                }
            }
            if (badCount > MAX_LISTED_BAD_BYTES) {
                badBytes.append(" ... (toplam ").append(badCount).append(")");
            }
            return new Decoded(text.toString(), firstBad, badBytes.toString());
        }
    }
}
