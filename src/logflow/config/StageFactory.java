package logflow.config;

import logflow.core.Stage;

/**
 * Bir aşama TÜRÜNÜN (yapılandırmadaki "type") fabrikası.
 * Yeni bir aşama eklemek için: bu arayüzü uygulayan bir sınıf yazın ve adını
 * {@code resources/META-INF/services/logflow.config.StageFactory} dosyasına ekleyin.
 * Yükleyici (PipelineLoader) veya kayıt (StageRegistry) kodu DEĞİŞMEZ.
 */
public interface StageFactory {

    /** Yapılandırmadaki tür adı, ör. "filter". */
    String type();

    /** Aşamanın kabul ettiği kayıt tipi; yükleyici zincirin tip uyumunu bununla denetler. */
    Class<?> inputType();

    /** Aşamanın ürettiği kayıt tipi. */
    Class<?> outputType();

    /** Parametreleri doğrular ve aşamayı oluşturur; geçersiz parametrede ConfigException. */
    Stage<?, ?> create(Params params);
}
