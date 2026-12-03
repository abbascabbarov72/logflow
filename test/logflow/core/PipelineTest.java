package logflow.core;

import logflow.testing.CollectingEmitter;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PipelineTest {

    private static Source<String> kaynak(String... satirlar) {
        return out -> {
            for (String s : satirlar) {
                out.emit(s);
            }
        };
    }

    @Test
    void stageOlmadanKaynaktanSinkeIter() {
        CollectingEmitter<String> c = new CollectingEmitter<>();
        Pipeline.from(kaynak("a", "b")).to(c::emit).run();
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
        Pipeline.from(kaynak("ab", "abc", "abcd")).then(uzunluk).then(ciftler).to(c::emit).run();
        assertEquals(List.of(2, 4), c.items());
    }

    @Test
    void stageHatasiPipelineExceptionaSarilirVeCloseCagrilir() {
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
                () -> Pipeline.from(kaynak("x")).then(bozuk).to(s -> { }).run());
        assertInstanceOf(StageException.class, e.getCause());
        assertEquals(List.of("open", "close"), olaylar);
    }
}
