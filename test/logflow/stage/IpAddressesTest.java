package logflow.stage;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IpAddressesTest {

    @Test
    void gecerliAdresler() {
        for (String s : new String[] {"192.0.2.1", "0.0.0.0", "255.255.255.255", "10.0.0.10",
                "::1", "::", "2001:db8::7", "2001:0db8:0000:0000:0000:ff00:0042:8329", "fe80::1:2",
                "::ffff:192.0.2.1", "64:ff9b::192.0.2.33", "1:2:3:4:5:6:192.0.2.1", "1::", "ABCD:ef01::"}) {
            assertTrue(IpAddresses.isValid(s), s);
        }
    }

    @Test
    void gecersizAdresler() {
        for (String s : new String[] {null, "", "256.1.1.1", "1.2.3", "1.2.3.4.5", "01.2.3.4", "1.2.3.-4", "a.b.c.d",
                "1.2.3.4 ", "example.com", "-", ":", ":::", "1:2:3:4:5:6:7:8:9", "1:2:3:4:5:6:7", "1::2::3",
                "12345::", "g::1", "::1.2.3.4:5", "1.2.3.4::", "1:2:3:4:5:6:7:1.2.3.4", "192.0.2.١"}) {
            assertFalse(IpAddresses.isValid(s), String.valueOf(s));
        }
    }
}
