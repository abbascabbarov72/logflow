package adaptor;

import java.util.List;

/**
 * HEDEF (Target) arayüz: istemcinin ({@link LogReport}) tanıdığı tek kaynak arayüzü.
 * Yeni bir kaynak türü bu arayüzü uyguladığı sürece rapor kodu değişmeden onu kullanabilir.
 */
public interface LogSource {

    /** Raporda kaydın yanında gösterilen kısa ad. */
    String name();

    /** Kaynaktaki tüm kayıtları okur. */
    List<LogEntry> read();
}
