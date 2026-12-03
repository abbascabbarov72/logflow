package logflow.config;

import logflow.core.Pipeline;
import logflow.core.Summarizable;

import java.util.List;

/** Yüklenmiş, çalışmaya hazır pipeline ve çalışma sonunda özet verecek bileşenleri. */
public record LoadedPipeline(String name, Pipeline pipeline, List<Object> components) {

    public LoadedPipeline {
        components = List.copyOf(components);
    }

    /** Bileşenlerin özet satırları (Summarizable olanlar), pipeline sırasıyla. */
    public List<String> summaries() {
        return components.stream()
                .filter(Summarizable.class::isInstance)
                .map(c -> ((Summarizable) c).summary())
                .toList();
    }
}
