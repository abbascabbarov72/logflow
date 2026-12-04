package logflow.stage;

/**
 * IP adresi BİÇİM denetimi. Bilerek {@code InetAddress.getByName} kullanılmaz: o metot IP olmayan
 * bir dizgi için DNS sorgusu yapar — doğrulama aşamasında ağa çıkmak hem yavaş hem güvensizdir.
 */
public final class IpAddresses {

    private IpAddresses() {}

    public static boolean isValid(String s) {
        return isIPv4(s) || isIPv6(s);
    }

    /** Dört ondalık bölüm, her biri 0..255, baştaki sıfırlar yok (ör. 192.0.2.1). */
    public static boolean isIPv4(String s) {
        if (s == null || s.isEmpty()) {
            return false;
        }
        String[] parts = s.split("\\.", -1);
        if (parts.length != 4) {
            return false;
        }
        for (String p : parts) {
            if (p.isEmpty() || p.length() > 3 || (p.length() > 1 && p.charAt(0) == '0')) {
                return false;
            }
            for (int i = 0; i < p.length(); i++) {
                if (p.charAt(i) < '0' || p.charAt(i) > '9') {
                    return false;
                }
            }
            if (Integer.parseInt(p) > 255) {
                return false;
            }
        }
        return true;
    }

    /** RFC 4291 metin biçimi: 8 grup onaltılık, bir kez "::" kısaltması, sonda gömülü IPv4 olabilir. */
    public static boolean isIPv6(String s) {
        if (s == null || s.length() < 2 || s.indexOf(':') < 0) {
            return false;
        }
        int dbl = s.indexOf("::");
        if (dbl >= 0 && s.indexOf("::", dbl + 1) >= 0) {
            return false; // "::" en fazla bir kez
        }
        String head = dbl >= 0 ? s.substring(0, dbl) : s;
        String tail = dbl >= 0 ? s.substring(dbl + 2) : "";
        int groups = 0;
        String[] h = head.isEmpty() ? new String[0] : head.split(":", -1);
        String[] t = tail.isEmpty() ? new String[0] : tail.split(":", -1);
        String[][] sides = {h, t};
        for (int side = 0; side < 2; side++) {
            String[] g = sides[side];
            for (int i = 0; i < g.length; i++) {
                // Gömülü IPv4 yalnızca adresin EN SON grubunda olabilir (ör. ::ffff:192.0.2.1)
                boolean isFinal = side == 1 ? i == g.length - 1 : dbl < 0 && i == g.length - 1;
                if (isFinal && g[i].indexOf('.') >= 0) {
                    if (!isIPv4(g[i])) {
                        return false;
                    }
                    groups += 2;
                } else if (isHexGroup(g[i])) {
                    groups++;
                } else {
                    return false;
                }
            }
        }
        return dbl >= 0 ? groups <= 7 : groups == 8;
    }

    private static boolean isHexGroup(String g) {
        if (g.isEmpty() || g.length() > 4) {
            return false;
        }
        for (int i = 0; i < g.length(); i++) {
            char c = g.charAt(i);
            boolean hex = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
            if (!hex) {
                return false;
            }
        }
        return true;
    }
}
