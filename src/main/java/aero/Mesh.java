package aero;

import java.io.*;
import java.util.*;

/** Named, immutable triangle lists in block units. UVs keep the input convention. */
public final class Mesh {
    static final int STRIDE = 5;
    final Map<String,float[]> parts;
    private final int vertices;

    Mesh(Map<String,float[]> parts) {
        this.parts = Collections.unmodifiableMap(parts);
        int count = 0;
        for (float[] data : parts.values()) count = Math.addExact(count, data.length / STRIDE);
        if (count == 0) throw new IllegalArgumentException("empty mesh");
        vertices = count;
    }

    public int vertices() { return vertices; }
    public Set<String> names() { return parts.keySet(); }

    /** Triangles and convex polygons with absolute or relative indices. No external file access. */
    public static Mesh obj(Reader input) throws IOException {
        BufferedReader reader = new BufferedReader(input);
        List<float[]> positions = new ArrayList<>(), uv = new ArrayList<>();
        Map<String,Buffer> buffers = new LinkedHashMap<>();
        String part = "root";
        int line = 0, vertices = 0, size = 0;
        for (String row; (row = reader.readLine()) != null;) {
            line++;
            if (row.length() > 65536 || (size += row.length() + 1) > 33554432)
                throw new IllegalArgumentException("oversize OBJ");
            int comment = row.indexOf('#');
            row = (comment < 0 ? row : row.substring(0, comment)).trim();
            if (row.indexOf('\ufffd') >= 0) throw new IllegalArgumentException("invalid UTF-8 at OBJ line " + line);
            if (row.isEmpty()) continue;
            String[] v = row.split("\\s+");
            try {
                switch (v[0]) {
                    case "o": case "g":
                        part = v.length > 1 ? row.substring(v[0].length()).trim() : "root";
                        break;
                    case "v": positions.add(vector(v,3)); break;
                    case "vt": uv.add(vector(v,2)); break;
                    case "f":
                        if (v.length < 4 || (vertices += (v.length - 3) * 3) > 3000000)
                            throw new IllegalArgumentException("face size");
                        Buffer out = buffers.computeIfAbsent(part, name -> new Buffer());
                        for (int i = 3; i < v.length; i++) {
                            append(out,v[1],positions,uv);
                            append(out,v[i-1],positions,uv);
                            append(out,v[i],positions,uv);
                        }
                        break;
                    case "s": case "mtllib": case "usemtl": case "vn": break;
                    default: throw new IllegalArgumentException("unsupported directive " + v[0]);
                }
            } catch (IndexOutOfBoundsException | IllegalArgumentException ex) {
                throw new IllegalArgumentException("OBJ line " + line, ex);
            }
            if (positions.size() + uv.size() > 2000000 || buffers.size() > 16384)
                throw new IllegalArgumentException("too many OBJ records");
        }
        Map<String,float[]> result = new LinkedHashMap<>();
        buffers.forEach((name,buffer) -> result.put(name, buffer.finish()));
        return new Mesh(result);
    }

    private static float[] vector(String[] parts, int count) {
        float[] result = new float[count];
        for (int j = 0; j < count; j++) {
            result[j] = Float.parseFloat(parts[j+1]);
            if (!Float.isFinite(result[j])) throw new IllegalArgumentException("non-finite vertex");
        }
        return result;
    }

    private static float[] at(List<float[]> items, String index) {
        int n = Integer.parseInt(index);
        return items.get(n < 0 ? items.size() + n : n - 1);
    }

    private static void append(Buffer out, String ref, List<float[]> positions, List<float[]> uv) {
        String[] p = ref.split("/", -1);
        if (p.length > 3) throw new IllegalArgumentException("vertex reference");
        float[] v = at(positions,p[0]);
        float[] t = p.length < 2 || p[1].isEmpty() ? null : at(uv,p[1]);
        out.put(v[0], v[1], v[2], t == null ? 0 : t[0], t == null ? 0 : t[1]);
    }

    static final class Buffer {
        private float[] data = new float[60];
        private int size;
        void put(float x, float y, float z, float u, float v) {
            if (size == data.length) data = Arrays.copyOf(data, size * 2);
            data[size++] = x; data[size++] = y; data[size++] = z;
            data[size++] = u; data[size++] = v;
        }
        float[] finish() { return Arrays.copyOf(data,size); }
    }
}
