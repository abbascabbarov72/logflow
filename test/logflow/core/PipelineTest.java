package logflow.core;

import logflow.testing.CollectingEmitter;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PipelineTest {

    private static Source<String> kaynak(String... satirlar) {
        return out -> {
            for (String s : satirlar) {
                out.emit(s);
            }
        };
    }

    /** open/close olaylarını kaydeden sink. */
    private static final class KayitliSink implements Sink<Object> {
        final List<String> olaylar;
        final List<Object> gelenler = new ArrayList<>();

        KayitliSink(List<String> olaylar) {
            this.olaylar = olaylar;
        }

        @Override
        public void open() {
            olaylar.add("sink-open");
        }

        @Override
        public void consume(Object item) {
            gelenler.add(item);
        }

        @Override
        public void close() {
            olaylar.add("sink-close");
        }
    }

    private static Stage<String, String> kayitliStage(String ad, List<String> olaylar) {
        return new Stage<>() {
            @Override
            public void process(String in, Emitter<String> out) {
                out.emit(in);
            }

            @Override
            public void open() {
                olaylar.add(ad + "-open");
            }

            @Override
            public void close() {
                olaylar.add(ad + "-close");
            }
        };
    }

    @Test
    void stageOlmadanKaynaktanSinkeIter() {
        CollectingEmitter<String> c = new CollectingEmitter<>();
        PipelineBuilder.from(kaynak("a", "b")).to(c::emit).run();
        assertEquals(List.of("a", "b"), c.items());
    }

    @Test
    void ortayaEklenenStageKomsulariDegistirmez() {
        Stage<String, Integer> uzunluk = (s, out) -> out.emit(s.length());
        Stage<Integer, Integer> ciftler = (n, out) -> {
            if (n % 2 == 0) {
                out.emit(n);
            }
        };
        CollectingEmitter<Integer> c = new CollectingEmitter<>();
        PipelineBuilder.from(kaynak("ab", "abc", "abcd")).via(uzunluk).via(ciftler).to(c::emit).run();
        assertEquals(List.of(2, 4), c.items());
    }

    @Test
    void yasamDongusuSirasiDogru() {
        List<String> olaylar = new ArrayList<>();
        KayitliSink sink = new KayitliSink(olaylar);
        PipelineBuilder.from(kaynak("x"))
                .via(kayitliStage("s1", olaylar))
                .via(kayitliStage("s2", olaylar))
                .to(sink)
                .run();
        assertEquals(List.of("sink-open", "s1-open", "s2-open", "s2-close", "s1-close", "sink-close"), olaylar);
        assertEquals(List.of("x"), sink.gelenler);
    }

    @Test
    void stageHatasiPipelineExceptionaSarilirVeHerSeyKapatilir() {
        List<String> olaylar = new ArrayList<>();
        Stage<String, String> bozuk = new Stage<>() {
            @Override
            public void process(String in, Emitter<String> out) throws StageException {
                throw new StageException("bozuk: " + in);
            }

            @Override
            public void open() {
                olaylar.add("open");
            }

            @Override
            public void close() {
                olaylar.add("close");
            }
        };
        PipelineException e = assertThrows(PipelineException.class,
                () -> PipelineBuilder.from(kaynak("x")).via(bozuk).to(new KayitliSink(olaylar)).run());
        assertInstanceOf(StageException.class, e.getCause());
        assertEquals(List.of("sink-open", "open", "close", "sink-close"), olaylar);
    }

    @Test
    void builderDegismezdirDallandirilabilir() {
        PipelineBuilder<String> kok = PipelineBuilder.from(kaynak("a", "bb"));
        PipelineBuilder<Integer> dal = kok.via((s, out) -> out.emit(s.length()));
        assertNotSame(kok, dal);

        CollectingEmitter<String> c1 = new CollectingEmitter<>();
        CollectingEmitter<Integer> c2 = new CollectingEmitter<>();
        Pipeline p1 = kok.to(c1::emit);
        Pipeline p2 = dal.to(c2::emit);
        p1.run();
        p2.run();
        assertEquals(0, p1.stageCount());
        assertEquals(1, p2.stageCount());
        assertEquals(List.of("a", "bb"), c1.items());
        assertEquals(List.of(1, 2), c2.items());
    }

    @Test
    void flushAkisSonundaYukaridanAsagiyaCagrilir() {
        // Biriktiren aşama: tüm girdileri toplar, akış sonunda tek bir toplam yayar.
        Stage<String, Integer> toplayici = new Stage<>() {
            int toplam;

            @Override
            public void process(String in, Emitter<Integer> out) {
                toplam += in.length();
            }

            @Override
            public void flush(Emitter<Integer> out) {
                out.emit(toplam);
            }
        };
        // Ardından gelen aşama da flush edilen değeri normal şekilde işlemeli.
        Stage<Integer, String> metin = (n, out) -> out.emit("toplam=" + n);

        CollectingEmitter<String> c = new CollectingEmitter<>();
        PipelineBuilder.from(kaynak("ab", "cde")).via(toplayici).via(metin).to(c::emit).run();
        assertEquals(List.of("toplam=5"), c.items());
    }

    @Test
    void assembleTipsizBilesenlerleKurar() {
        CollectingEmitter<Object> c = new CollectingEmitter<>();
        Stage<String, Integer> uzunluk = (s, out) -> out.emit(s.length());
        Pipeline.assemble(kaynak("abc"), List.of(uzunluk), c::emit).run();
        assertEquals(List.of(3), c.items());
    }

    @Test
    void pipelineFromKisayoluBuilderDondurur() {
        CollectingEmitter<String> c = new CollectingEmitter<>();
        Pipeline.from(kaynak("z")).to(c::emit).run();
        assertEquals(List.of("z"), c.items());
    }
}
