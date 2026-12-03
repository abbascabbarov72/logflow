package logflow.config;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Harici kütüphane gerektirmeyen, YAML'ın yapılandırma için yeterli bir ALT KÜMESİNİ okuyan ayrıştırıcı.
 *
 * <p>Desteklenenler: girintili eşlemeler (key: value), blok listeler ("- "), liste içinde eşleme,
 * satır içi {@code { a: 1, b: [x, y] }} ve {@code [x, y]}, tek/çift tırnaklı metinler, # yorumları.
 * Skaler tipler: tamsayı → Long, ondalık → Double, true/false → Boolean, null/~ → null,
 * diğerleri → String. Tırnaklı değerler her zaman String'dir.
 *
 * <p>Desteklenmeyenler (anlaşılır hata verir): sekme ile girinti, çok satırlı metin (| ve &gt;),
 * çapa/takma ad (&amp;, *), birden fazla belge (---).
 *
 * <p>Sonuç: {@code Map<String,Object>}, {@code List<Object>} ve skalerlerden oluşan bir ağaç.
 */
public final class MiniYaml {

    private record Line(int number, int indent, String text) {}

    private final List<Line> lines = new ArrayList<>();
    private int pos;

    private MiniYaml(String source) {
        String[] raw = source.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        for (int i = 0; i < raw.length; i++) {
            String s = stripComment(raw[i], i + 1);
            if (s.isBlank()) {
                continue;
            }
            int indent = 0;
            while (indent < s.length() && s.charAt(indent) == ' ') {
                indent++;
            }
            if (s.charAt(indent) == '\t') {
                throw error(i + 1, "girinti için sekme (tab) kullanılamaz, boşluk kullanın");
            }
            String text = s.substring(indent).stripTrailing();
            if (text.equals("---") || text.equals("...")) {
                if (!lines.isEmpty()) {
                    throw error(i + 1, "birden fazla YAML belgesi desteklenmiyor");
                }
                continue;
            }
            lines.add(new Line(i + 1, indent, text));
        }
    }

    /** YAML metnini ağaca çevirir. Boş metin → boş eşleme. */
    public static Object parse(String source) {
        MiniYaml y = new MiniYaml(source);
        if (y.lines.isEmpty()) {
            return new LinkedHashMap<String, Object>();
        }
        Object result = y.block(y.lines.get(0).indent());
        if (y.pos < y.lines.size()) {
            Line l = y.lines.get(y.pos);
            throw error(l.number(), "beklenmeyen girinti: '" + l.text() + "'");
        }
        return result;
    }

    // ---- blok yapı -------------------------------------------------------------------

    private Object block(int indent) {
        Line first = lines.get(pos);
        if (isSeqItem(first.text())) {
            return sequence(indent);
        }
        return mapping(indent);
    }

    private Map<String, Object> mapping(int indent) {
        Map<String, Object> map = new LinkedHashMap<>();
        while (pos < lines.size()) {
            Line l = lines.get(pos);
            if (l.indent() < indent) {
                break;
            }
            if (l.indent() > indent) {
                throw error(l.number(), "beklenmeyen girinti: '" + l.text() + "'");
            }
            if (isSeqItem(l.text())) {
                throw error(l.number(), "eşleme içinde beklenmeyen liste öğesi: '" + l.text() + "'");
            }
            int colon = findKeyColon(l.text());
            if (colon < 0) {
                throw error(l.number(), "'anahtar: değer' bekleniyordu, '" + l.text() + "' bulundu");
            }
            String key = unquoteKey(l.text().substring(0, colon).strip(), l.number());
            if (map.containsKey(key)) {
                throw error(l.number(), "'" + key + "' anahtarı iki kez tanımlanmış");
            }
            String rest = l.text().substring(colon + 1).strip();
            pos++;
            map.put(key, rest.isEmpty() ? nested(indent, l.number()) : scalarOrFlow(rest, l.number()));
        }
        return map;
    }

    /** "key:" sonrası alt blok: daha girintili satırlar ya da aynı girintide "- " listesi. */
    private Object nested(int parentIndent, int lineNo) {
        if (pos >= lines.size()) {
            return null;
        }
        Line next = lines.get(pos);
        if (next.indent() > parentIndent || (next.indent() == parentIndent && isSeqItem(next.text()))) {
            return block(next.indent());
        }
        return null;
    }

    private List<Object> sequence(int indent) {
        List<Object> list = new ArrayList<>();
        while (pos < lines.size()) {
            Line l = lines.get(pos);
            if (l.indent() < indent || (l.indent() == indent && !isSeqItem(l.text()))) {
                break;
            }
            if (l.indent() > indent) {
                throw error(l.number(), "beklenmeyen girinti: '" + l.text() + "'");
            }
            String rest = l.text().length() > 1 ? l.text().substring(2).strip() : "";
            if (rest.isEmpty()) {
                pos++;
                list.add(nested(indent, l.number()));
            } else if (findKeyColon(rest) >= 0 && !rest.startsWith("{") && !rest.startsWith("[")) {
                // "- key: value" → öğe bir eşleme; ilk satırı, içeriğin başladığı sütunda sanal bir satır yap
                int column = l.indent() + l.text().indexOf(rest);
                lines.set(pos, new Line(l.number(), column, rest));
                list.add(mapping(column));
            } else {
                pos++;
                list.add(scalarOrFlow(rest, l.number()));
            }
        }
        return list;
    }

    private static boolean isSeqItem(String text) {
        return text.equals("-") || text.startsWith("- ");
    }

    // ---- satır içi (flow) ve skalerler ------------------------------------------------

    private Object scalarOrFlow(String text, int lineNo) {
        if (text.startsWith("|") || text.startsWith(">") && !text.startsWith(">=")) {
            throw error(lineNo, "çok satırlı metin (| veya >) desteklenmiyor; değeri tırnak içine alın");
        }
        if (text.startsWith("&") || text.startsWith("*")) {
            throw error(lineNo, "çapa/takma ad (& veya *) desteklenmiyor");
        }
        char c0 = text.charAt(0);
        if (c0 != '{' && c0 != '[' && c0 != '"' && c0 != '\'') {
            return typed(text); // blok bağlamında düz skaler: virgül vb. dahil tüm metin
        }
        Flow f = new Flow(text, lineNo);
        Object v = f.value();
        f.skipSpaces();
        if (!f.atEnd()) {
            throw error(lineNo, "değerden sonra beklenmeyen karakterler: '" + text.substring(f.i) + "'");
        }
        return v;
    }

    private static final class Flow {
        final String s;
        final int lineNo;
        int i;

        Flow(String s, int lineNo) {
            this.s = s;
            this.lineNo = lineNo;
        }

        boolean atEnd() {
            return i >= s.length();
        }

        void skipSpaces() {
            while (i < s.length() && s.charAt(i) == ' ') {
                i++;
            }
        }

        Object value() {
            skipSpaces();
            if (atEnd()) {
                return null;
            }
            char c = s.charAt(i);
            if (c == '{') {
                return map();
            }
            if (c == '[') {
                return list();
            }
            if (c == '"' || c == '\'') {
                return quoted();
            }
            return plain();
        }

        Map<String, Object> map() {
            Map<String, Object> m = new LinkedHashMap<>();
            i++; // {
            skipSpaces();
            if (!atEnd() && s.charAt(i) == '}') {
                i++;
                return m;
            }
            while (true) {
                skipSpaces();
                Object k = (!atEnd() && (s.charAt(i) == '"' || s.charAt(i) == '\'')) ? quoted() : plainKey();
                String key = String.valueOf(k);
                skipSpaces();
                if (atEnd() || s.charAt(i) != ':') {
                    throw error(lineNo, "satır içi eşlemede '" + key + "' anahtarından sonra ':' bekleniyordu");
                }
                i++;
                if (m.containsKey(key)) {
                    throw error(lineNo, "'" + key + "' anahtarı iki kez tanımlanmış");
                }
                m.put(key, value());
                skipSpaces();
                if (atEnd()) {
                    throw error(lineNo, "satır içi eşleme kapanmamış: '}' eksik");
                }
                char c = s.charAt(i++);
                if (c == '}') {
                    return m;
                }
                if (c != ',') {
                    throw error(lineNo, "satır içi eşlemede ',' veya '}' bekleniyordu, '" + c + "' bulundu");
                }
            }
        }

        List<Object> list() {
            List<Object> l = new ArrayList<>();
            i++; // [
            skipSpaces();
            if (!atEnd() && s.charAt(i) == ']') {
                i++;
                return l;
            }
            while (true) {
                l.add(value());
                skipSpaces();
                if (atEnd()) {
                    throw error(lineNo, "satır içi liste kapanmamış: ']' eksik");
                }
                char c = s.charAt(i++);
                if (c == ']') {
                    return l;
                }
                if (c != ',') {
                    throw error(lineNo, "satır içi listede ',' veya ']' bekleniyordu, '" + c + "' bulundu");
                }
            }
        }

        String quoted() {
            char q = s.charAt(i++);
            StringBuilder b = new StringBuilder();
            while (true) {
                if (atEnd()) {
                    throw error(lineNo, "tırnak kapanmamış: " + q + " eksik");
                }
                char c = s.charAt(i++);
                if (c == q) {
                    if (q == '\'' && !atEnd() && s.charAt(i) == '\'') { // '' → '
                        b.append('\'');
                        i++;
                        continue;
                    }
                    return b.toString();
                }
                if (q == '"' && c == '\\' && !atEnd()) {
                    char e = s.charAt(i++);
                    b.append(switch (e) {
                        case 'n' -> '\n';
                        case 't' -> '\t';
                        case '"', '\\', '/' -> e;
                        default -> throw error(lineNo, "çift tırnak içinde geçersiz kaçış dizisi '\\" + e
                                + "'. Windows yolu için tek tırnak ('C:\\klasor\\dosya.txt'), "
                                + "tırnaksız yazım ya da / kullanın");
                    });
                } else {
                    b.append(c);
                }
            }
        }

        String plainKey() {
            int start = i;
            while (!atEnd() && s.charAt(i) != ':' && s.charAt(i) != ',' && s.charAt(i) != '}') {
                i++;
            }
            return s.substring(start, i).strip();
        }

        Object plain() {
            int start = i;
            while (!atEnd()) {
                char c = s.charAt(i);
                if (c == ',' || c == ']' || c == '}') {
                    break;
                }
                i++;
            }
            return typed(s.substring(start, i).strip());
        }
    }

    static Object typed(String v) {
        if (v.isEmpty() || v.equals("null") || v.equals("~")) {
            return null;
        }
        if (v.equals("true")) {
            return Boolean.TRUE;
        }
        if (v.equals("false")) {
            return Boolean.FALSE;
        }
        if (v.matches("-?\\d{1,18}")) {
            return Long.parseLong(v);
        }
        if (v.matches("-?\\d+\\.\\d+")) {
            return Double.parseDouble(v);
        }
        return v;
    }

    // ---- yardımcılar ------------------------------------------------------------------

    /** Tırnak dışındaki "anahtar:" iki noktasının yeri (ardından boşluk veya satır sonu gelmeli). */
    private static int findKeyColon(String text) {
        char quote = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quote != 0) {
                if (c == quote) {
                    quote = 0;
                }
            } else if ((c == '"' || c == '\'') && i == 0) {
                quote = c;
            } else if (c == '{' || c == '[') {
                return -1;
            } else if (c == ':' && (i + 1 == text.length() || text.charAt(i + 1) == ' ')) {
                return i;
            }
        }
        return -1;
    }

    private static String unquoteKey(String key, int lineNo) {
        if (key.isEmpty()) {
            throw error(lineNo, "boş anahtar");
        }
        if (key.length() >= 2 && (key.charAt(0) == '"' || key.charAt(0) == '\'')
                && key.charAt(key.length() - 1) == key.charAt(0)) {
            return key.substring(1, key.length() - 1);
        }
        return key;
    }

    /**
     * '#' ile başlayan yorumu atar (tırnak içindeki # korunur; # öncesinde boşluk gerekir).
     * Tırnak yalnızca bir değerin BAŞINDA açılır; "Abbas'ın" gibi kelime içi kesme işareti tırnak değildir.
     */
    private static String stripComment(String line, int lineNo) {
        char quote = 0;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quote != 0) {
                if (c == quote) {
                    quote = 0;
                }
            } else if ((c == '"' || c == '\'') && (i == 0 || " :[{,-".indexOf(line.charAt(i - 1)) >= 0)) {
                quote = c;
            } else if (c == '#' && (i == 0 || line.charAt(i - 1) == ' ')) {
                return line.substring(0, i);
            }
        }
        return line;
    }

    private static ConfigException error(int lineNo, String message) {
        return new ConfigException("YAML satır " + lineNo + ": " + message);
    }
}
