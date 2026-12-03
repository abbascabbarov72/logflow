package logflow.io;

import logflow.core.Sink;
import logflow.core.Summarizable;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Kayıtları bir çıktı dosyasına satır satır yazar.
 * Yazma arabelleklidir: close() çağrılmazsa arabellekte kalan çıktı sessizce kaybolur.
 * Bu yüzden dosya open()'da açılır, close()'da mutlaka kapatılır (Pipeline finally'de çağırır).
 */
public final class FileSink implements Sink<Object>, Summarizable {

    private final Path file;
    private BufferedWriter writer;
    private long count;

    public FileSink(Path file) {
        this.file = file;
    }

    /** Dosyayı açar; üst klasör yoksa oluşturur (ör. output/). */
    @Override
    public void open() {
        try {
            Path parent = file.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Çıktı dosyası açılamadı: " + file, e);
        }
    }

    @Override
    public void consume(Object item) {
        if (writer == null) {
            throw new IllegalStateException("FileSink açık değil: önce open() çağrılmalı");
        }
        try {
            writer.write(LineFormat.of(item));
            writer.write('\n');
            count++;
        } catch (IOException e) {
            throw new UncheckedIOException("Yazma hatası: " + file, e);
        }
    }

    @Override
    public void close() {
        if (writer == null) {
            return;
        }
        try {
            writer.close();
        } catch (IOException e) {
            throw new UncheckedIOException("Çıktı dosyası kapatılamadı: " + file, e);
        } finally {
            writer = null;
        }
    }

    public long count() {
        return count;
    }

    @Override
    public String summary() {
        return count + " kayıt " + file + " dosyasına yazıldı";
    }
}
