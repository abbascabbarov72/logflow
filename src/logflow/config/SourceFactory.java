package logflow.config;

import logflow.core.Source;

/** Kaynak türü fabrikası (ör. "file"). Kayıt: META-INF/services/logflow.config.SourceFactory */
public interface SourceFactory {

    String type();

    Class<?> outputType();

    Source<?> create(Params params);
}
