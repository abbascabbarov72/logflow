package logflow.config;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Bir bileşenin yapılandırma parametreleri; tip denetimli erişim sağlar.
 * Hata mesajları parametrenin YERİNİ (ör. "stages[1] (filter)") ve ne beklendiğini söyler.
 * Fabrika hangi parametreleri okuduysa bunlar "kullanılmış" sayılır; kalanlar
 * {@link #rejectUnknown()} ile yazım hatası olarak bildirilir (ör. "feild").
 */
public final class Params {

    private final String where;
    private final Map<String, Object> values;
    private final Set<String> used = new LinkedHashSet<>();

    public Params(String where, Map<String, Object> values) {
        this.where = where;
        this.values = values == null ? Map.of() : new LinkedHashMap<>(values);
    }

    public String where() {
        return where;
    }

    public String requireString(String name) {
        Object v = require(name);
        if (!(v instanceof String s) || s.isBlank()) {
            throw typeError(name, "boş olmayan bir metin", v);
        }
        return s;
    }

    public String optionalString(String name, String fallback) {
        return values.containsKey(name) ? requireString(name) : mark(name, fallback);
    }

    public long requireLong(String name) {
        Object v = require(name);
        if (!(v instanceof Long l)) {
            throw typeError(name, "bir tamsayı", v);
        }
        return l;
    }

    public List<String> requireStringList(String name) {
        Object v = require(name);
        if (!(v instanceof List<?> list) || list.isEmpty()) {
            throw typeError(name, "boş olmayan bir metin listesi (ör. [a, b])", v);
        }
        List<String> out = new ArrayList<>();
        for (Object o : list) {
            if (!(o instanceof String s)) {
                throw typeError(name, "yalnızca metinlerden oluşan bir liste", v);
            }
            out.add(s);
        }
        return out;
    }

    /** Tipi bileşene göre değişen ham değer (ör. filtrenin 'value' parametresi). */
    public Object requireValue(String name) {
        return require(name);
    }

    /** Okunmamış (tanımsız) parametre varsa yapılandırma hatası. */
    public void rejectUnknown() {
        for (String k : values.keySet()) {
            if (!used.contains(k)) {
                throw error("bilinmeyen parametre '" + k + "' (geçerli parametreler: "
                        + (used.isEmpty() ? "yok" : String.join(", ", used)) + ")");
            }
        }
    }

    public ConfigException error(String message) {
        return new ConfigException(where + ": " + message);
    }

    private Object require(String name) {
        used.add(name);
        if (!values.containsKey(name) || values.get(name) == null) {
            throw error("zorunlu parametre '" + name + "' eksik");
        }
        return values.get(name);
    }

    private <T> T mark(String name, T fallback) {
        used.add(name);
        return fallback;
    }

    private ConfigException typeError(String name, String expected, Object actual) {
        return error("'" + name + "' parametresi " + expected + " olmalı, " + describe(actual) + " verildi");
    }

    static String describe(Object v) {
        if (v instanceof String s) {
            return "metin \"" + s + "\"";
        }
        if (v instanceof Long || v instanceof Double) {
            return "sayı " + v;
        }
        if (v instanceof Boolean) {
            return "mantıksal değer " + v;
        }
        if (v instanceof List) {
            return "liste " + v;
        }
        if (v instanceof Map) {
            return "eşleme " + v;
        }
        return String.valueOf(v);
    }
}
