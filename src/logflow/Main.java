package logflow;

import logflow.cli.CliOptions;
import logflow.cli.CliPipeline;
import logflow.config.ConfigException;
import logflow.config.LoadedPipeline;
import logflow.config.PipelineLoader;
import logflow.core.PipelineException;
import logflow.core.RunSummary;

import java.io.UncheckedIOException;
import java.nio.file.Path;

/**
 * Yalnızca: argümanları oku, pipeline'ı kur (yapılandırmadan ya da bayraklardan), run() çağır,
 * özeti yazdır. İş mantığı yok.
 *
 * <pre>
 * logflow --config configs/error-report.yaml          (Artım 4: yapılandırma dosyası)
 * logflow data/access-small.log --min-status 400 ...  (Artım 3: komut satırı bayrakları)
 * </pre>
 *
 * Çıkış kodları: 0 başarı, 1 çalışma zamanı hatası (G/Ç), 2 yapılandırma/kullanım hatası.
 */
public final class Main {

    public static void main(String[] args) {
        // 1) Argümanları oku ve pipeline'ı kur — buradaki hatalar YAPILANDIRMA hatasıdır
        LoadedPipeline loaded;
        try {
            if (args.length > 0 && args[0].equals("--config")) {
                if (args.length != 2) {
                    throw new IllegalArgumentException("Kullanım: logflow --config <yapılandırma.yaml>");
                }
                loaded = PipelineLoader.withDiscoveredFactories().load(Path.of(args[1]));
            } else {
                loaded = CliPipeline.assemble(CliOptions.parse(args));
            }
        } catch (ConfigException e) {
            System.err.println("Yapılandırma hatası: " + e.getMessage());
            System.err.println("(Hiçbir veri işlenmedi.)");
            System.exit(2);
            return;
        } catch (IllegalArgumentException e) {
            System.err.println("Hata: " + e.getMessage());
            System.err.println(CliOptions.USAGE);
            System.err.println("  veya: logflow --config <yapılandırma.yaml>");
            System.exit(2);
            return;
        }

        // 2) Çalıştır — buradaki hatalar ÇALIŞMA ZAMANI hatasıdır
        int exit = 0;
        try {
            loaded.pipeline().run();
        } catch (UncheckedIOException | PipelineException e) {
            System.err.println("Çalışma zamanı hatası: " + e.getMessage());
            exit = 1;
        }

        // 3) Özet — hata olsa bile: o ana kadar ne işlendiği bilinmeli
        System.out.println("--- " + loaded.name() + " ---");
        for (String line : loaded.summaries()) {
            System.out.println("    " + line);
        }
        RunSummary run = loaded.pipeline().lastRun();
        if (run != null) {
            for (String line : run.lines()) {
                System.out.println("    " + line);
            }
        }
        if (exit != 0) {
            System.exit(exit);
        }
    }
}
