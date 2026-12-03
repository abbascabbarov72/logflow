package logflow.core;

/** Çalışma sonunda tek satırlık özet verebilen bileşen (ör. "4 hatalı satır atlandı"). */
public interface Summarizable {
    String summary();
}
