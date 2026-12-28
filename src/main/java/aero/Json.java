package aero;

import java.util.*;
import java.util.regex.*;

/** Asset parser with bounded nesting. Reject duplicate keys and non-finite numbers. */
final class Json {
    private static final Pattern NUMBER = Pattern.compile("-?(?:0|[1-9][0-9]*)(?:\\.[0-9]+)?(?:[eE][-+]?[0-9]+)?");
    private final String source;
    private int offset, tokens;

    private Json(String text) {
        if (text.length() > 16 * 1024 * 1024) throw new IllegalArgumentException("asset too large");
        source = text;
    }

    static Map<String,Object> read(String text) {
        Json json = new Json(text);
        Object value = json.value(0);
        json.space();
        if (json.offset != text.length()) throw json.invalid();
        return object(value);
    }

    @SuppressWarnings("unchecked")
    static Map<String,Object> object(Object value) {
        if (!(value instanceof Map)) throw new IllegalArgumentException("expected object");
        return (Map<String,Object>)value;
    }

    static Map<String,Object> section(Map<String,Object> parent, String key) {
        return parent.containsKey(key) ? object(parent.get(key)) : Collections.emptyMap();
    }

    static void fields(Map<String,Object> map, String... allowed) {
        List<String> keys = Arrays.asList(allowed);
        for (String key : map.keySet()) if (!keys.contains(key))
            throw new IllegalArgumentException("unknown animation field " + key);
    }

    static List<?> list(Object value) {
        if (!(value instanceof List)) throw new IllegalArgumentException("expected array");
        return (List<?>)value;
    }

    static double number(Object value) {
        if (!(value instanceof Double)) throw new IllegalArgumentException("expected number");
        return (Double)value;
    }

    static String text(Object value) {
        if (!(value instanceof String)) throw new IllegalArgumentException("expected string");
        return (String)value;
    }

    static double[] vector(Object value, int n) {
        List<?> cells = list(value);
        if (cells.size() != n) throw new IllegalArgumentException("vector length");
        double[] v = new double[n];
        for (int i = 0; i < n; i++) v[i] = number(cells.get(i));
        return v;
    }

    private Object value(int depth) {
        if (depth > 64 || ++tokens > 1000000) throw invalid();
        if (take('{')) {
            Map<String,Object> result = new LinkedHashMap<>();
            if (!take('}')) {
                do {
                    if (!take('"')) throw invalid();
                    String key = string();
                    if (!take(':') || result.containsKey(key)) throw invalid();
                    result.put(key, value(depth + 1));
                } while (take(','));
                if (!take('}')) throw invalid();
            }
            return result;
        }
        if (take('[')) {
            List<Object> result = new ArrayList<>();
            if (!take(']')) {
                do { result.add(value(depth + 1)); } while (take(','));
                if (!take(']')) throw invalid();
            }
            return result;
        }
        if (take('"')) return string();
        if (source.startsWith("null", offset)) { offset += 4; return null; }
        if (source.startsWith("true", offset)) { offset += 4; return true; }
        if (source.startsWith("false", offset)) { offset += 5; return false; }
        Matcher number = NUMBER.matcher(source).region(offset, source.length());
        if (!number.lookingAt()) throw invalid();
        offset = number.end();
        double result = Double.parseDouble(number.group());
        if (!Double.isFinite(result)) throw invalid();
        return result;
    }

    private String string() {
        StringBuilder out = new StringBuilder();
        while (offset < source.length()) {
            char c = source.charAt(offset++);
            if (c == '"') return out.toString();
            if (c < 32) throw invalid();
            if (c == '\\') {
                if (offset == source.length()) throw invalid();
                char code = source.charAt(offset++);
                if (code == 'u') {
                    if (offset + 4 > source.length()) throw invalid();
                    int x = 0;
                    for (int i = 0; i < 4; i++) {
                        int d = Character.digit(source.charAt(offset++), 16);
                        if (d < 0) throw invalid();
                        x = x * 16 + d;
                    }
                    c = (char)x;
                } else {
                    int index = "\"\\/bfnrt".indexOf(code);
                    if (index == -1) throw invalid();
                    c = "\"\\/\b\f\n\r\t".charAt(index);
                }
            }
            out.append(c);
        }
        throw invalid();
    }

    private boolean take(char c) {
        space();
        if (offset == source.length() || source.charAt(offset) != c) return false;
        offset++;
        return true;
    }

    private void space() {
        while (offset < source.length() && " \t\r\n".indexOf(source.charAt(offset)) >= 0) offset++;
    }

    private IllegalArgumentException invalid() {
        return new IllegalArgumentException("invalid model JSON at " + offset);
    }
}
