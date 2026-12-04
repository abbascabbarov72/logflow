package logflow.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ErrorPolicyTest {

    @Test
    void basitPolitikalarCozulur() {
        assertSame(ErrorPolicy.failFast(), ErrorPolicy.parse("fail_fast"));
        assertSame(ErrorPolicy.skip(), ErrorPolicy.parse(" skip "));
        assertSame(ErrorPolicy.deadLetter(), ErrorPolicy.parse("dead_letter"));
    }

    @Test
    void retryVeTukenmeSonrasiPolitika() {
        ErrorPolicy r = ErrorPolicy.parse("retry(3)");
        assertEquals(ErrorPolicy.Kind.RETRY, r.kind());
        assertEquals(3, r.retries());
        assertSame(ErrorPolicy.failFast(), r.whenExhausted());
        assertFalse(r.needsDeadLetter());

        ErrorPolicy d = ErrorPolicy.parse("retry( 2 , dead_letter )");
        assertEquals(2, d.retries());
        assertSame(ErrorPolicy.deadLetter(), d.whenExhausted());
        assertTrue(d.needsDeadLetter());
        assertEquals(ErrorPolicy.retry(2, ErrorPolicy.deadLetter()), d);
    }

    @Test
    void toStringYapilandirmaMetniniGeriVerir() {
        for (String s : new String[] {"fail_fast", "skip", "dead_letter", "retry(3)", "retry(1, skip)", "retry(10, dead_letter)"}) {
            assertEquals(s, ErrorPolicy.parse(s).toString());
            assertEquals(ErrorPolicy.parse(s), ErrorPolicy.parse(ErrorPolicy.parse(s).toString()));
        }
        assertEquals("retry(2)", ErrorPolicy.parse("retry(2, fail_fast)").toString());
    }

    @Test
    void gecersizMetinlerAnlasilirHataVerir() {
        for (String s : new String[] {"", "atla", "SKIP", "retry", "retry()", "retry(-1)", "retry(0)", "retry(11)",
                "retry(99999999999)", "retry(2, retry(1))", "retry(2, atla)", "retry(2,)"}) {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> ErrorPolicy.parse(s), s);
            assertTrue(e.getMessage().contains("retry sayısı") || e.getMessage().contains("geçersiz hata politikası"), e.getMessage());
        }
        assertThrows(IllegalArgumentException.class, () -> ErrorPolicy.parse(null));
        assertThrows(IllegalArgumentException.class, () -> ErrorPolicy.retry(1, ErrorPolicy.retry(1)));
    }
}
