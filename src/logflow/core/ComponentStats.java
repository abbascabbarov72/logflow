package logflow.core;

/**
 * Bir bileşenin (kaynak ya da aşama) bir çalışmadaki sayaçları — değişmez anlık görüntü.
 *
 * <p>Her girdi tam olarak BİR sonuca varır: geçti (≥1 çıktı), elendi (0 çıktı, hata yok — ör. filtre
 * ya da toplama), atlandı (skip), dead-letter'a gitti ya da pipeline'ı durdurdu (failed). Bu yüzden:
 * {@code in = passed + dropped + skipped + deadLettered + failed}. Bir girdiden birden fazla çıktı
 * ya da flush'ta üretilen çıktılar {@code generated} olarak sayılır: {@code out = passed + generated}.
 *
 * @param name         bileşen adı (ör. source, parse, validate)
 * @param policy       uygulanan hata politikası
 * @param in           gelen kayıt sayısı (kaynak için: okunan veri kaydı)
 * @param out          aşağı akışa yayılan kayıt sayısı
 * @param dropped      bilerek elenen (hata olmayan) kayıtlar
 * @param skipped      hata nedeniyle atlanan kayıtlar
 * @param deadLettered dead-letter kanalına gönderilen kayıtlar
 * @param failed       fail_fast ile pipeline'ı durduran kayıt (0 ya da 1)
 * @param retries      yapılan ek deneme sayısı
 * @param generated    girdi sayısını aşan ek çıktılar (çoğaltma, flush)
 */
public record ComponentStats(String name, String policy, long in, long out, long dropped, long skipped,
                             long deadLettered, long failed, long retries, long generated) {

    /** Başarıyla geçip çıktı üreten girdi sayısı. */
    public long passed() {
        return out - generated;
    }

    /** Bileşen kendi içinde tutarlı mı: her girdi tam bir sonuca vardı mı? */
    public boolean balanced() {
        return passed() >= 0 && in == passed() + dropped + skipped + deadLettered + failed;
    }
}
