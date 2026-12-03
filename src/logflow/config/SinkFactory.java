package logflow.config;

import logflow.core.Sink;

/** Hedef (sink) türü fabrikası (ör. "file", "console"). Kayıt: META-INF/services/logflow.config.SinkFactory */
public interface SinkFactory {

    String type();

    /** Kabul edilen kayıt tipi; varsayılan: her şey. */
    default Class<?> inputType() {
        return Object.class;
    }

    Sink<?> create(Params params);
}
