package aero;

import java.util.*;
import static aero.Json.*;

/** Parse a single texture's geometry. Resource resolution stays in the consuming mod. */
public final class Geometry {
    private Geometry() {}

    /** Blockbench's Java block export, with explicit face UVs on the 16-unit texture grid. */
    public static Mesh block(String json) {
        Map<String,Object> input = read(json);
        Map<String,Mesh.Buffer> parts = new LinkedHashMap<>();
        int index = 0;
        for (Object item : list(input.get("elements"))) {
            Map<String,Object> box = object(item);
            if (index >= 16384) throw new IllegalArgumentException("element count");
            String name = text(box.getOrDefault("name","element" + index++));
            Mesh.Buffer out = parts.computeIfAbsent(name,k -> new Mesh.Buffer());
            double[] min = vector(box.get("from"),3), max = vector(box.get("to"),3);
            double[][] corners = new double[8][3];
            for (int i = 0; i < 8; i++) for (int j = 0; j < 3; j++)
                corners[i][j] = (i & (1<<j)) == 0 ? min[j] : max[j];
            if (box.containsKey("rotation")) rotate(corners,object(box.get("rotation")));
            section(box,"faces").forEach((side,value) -> {
                Map<String,Object> face = object(value);
                if (face.containsKey("texture") && face.get("texture") == null) return;
                double[] uv = vector(face.get("uv"),4);
                int angle = integer(face.getOrDefault("rotation",0.0));
                if (angle % 90 != 0 || angle >= 360) throw new IllegalArgumentException("face angle");
                int[] ids = order(side);
                for (int k : new int[]{0,1,2,0,2,3}) {
                    double[] p = corners[ids[k]];
                    int t = (k + angle / 90) & 3;
                    out.put(small(p[0]/16),small(p[1]/16),small(p[2]/16),
                            small(uv[t < 2 ? 0 : 2]/16),small(uv[t==1 || t==2 ? 3 : 1]/16));
                }
            });
        }
        Map<String,float[]> result = new LinkedHashMap<>();
        parts.forEach((key,b) -> result.put(key,b.finish()));
        return new Mesh(result);
    }

    private static void rotate(double[][] points, Map<String,Object> transform) {
        String axis = text(transform.get("axis"));
        int normal = "xyz".indexOf(axis);
        if (axis.length() != 1 || normal < 0) throw new IllegalArgumentException("rotation axis");
        int i = (normal+1)%3, j = (normal+2)%3;
        double[] pivot = vector(transform.get("origin"),3);
        double angle = Math.toRadians(number(transform.get("angle")));
        double c = Math.cos(angle), s = Math.sin(angle);
        double factor = Boolean.TRUE.equals(transform.get("rescale")) ? 1/Math.abs(c) : 1;
        for (double[] point : points) {
            double a = point[i]-pivot[i], b = point[j]-pivot[j];
            point[i] = pivot[i]+(a*c-b*s)*factor;
            point[j] = pivot[j]+(b*c+a*s)*factor;
        }
    }

    private static int[] order(String side) {
        switch (side) {
            case "south": return new int[]{6,4,5,7};
            case "north": return new int[]{3,1,0,2};
            case "up": return new int[]{2,6,7,3};
            case "down": return new int[]{4,0,1,5};
            case "east": return new int[]{7,5,1,3};
            case "west": return new int[]{2,0,4,6};
            default: throw new IllegalArgumentException("unknown face " + side);
        }
    }

    /** Three.js BufferGeometry or a scene of named, matrix-transformed, static meshes. */
    public static Mesh three(String json) {
        Map<String,Object> root = read(json);
        Map<String,float[]> result = new LinkedHashMap<>();
        if (root.containsKey("object")) {
            Map<String,Map<String,Object>> library = new HashMap<>();
            for (Object item : list(root.get("geometries"))) {
                Map<String,Object> entry = object(item);
                if (library.put(text(entry.get("uuid")),entry) != null)
                    throw new IllegalArgumentException("duplicate geometry");
            }
            visit(object(root.get("object")), library, result, identity(), new int[]{0});
        } else result.put(text(root.getOrDefault("name","root")), decode(root,identity(),new int[]{0}));
        return new Mesh(result);
    }

    private static double[] identity() { return new double[]{1,0,0,0, 0,1,0,0, 0,0,1,0, 0,0,0,1}; }

    private static void visit(Map<String,Object> node, Map<String,Map<String,Object>> library,
                              Map<String,float[]> parts, double[] base, int[] count) {
        double[] m = base;
        if (node.containsKey("matrix")) {
            double[] local = vector(node.get("matrix"),16);
            if (local[3] != 0 || local[7] != 0 || local[11] != 0 || local[15] != 1)
                throw new IllegalArgumentException("affine matrices required");
            m = new double[16];
            for (int i=0;i<16;i++) for(int k=0;k<4;k++)
                m[i] += base[4*k+i%4]*local[i/4*4+k];
        } else if (node.containsKey("position") || node.containsKey("quaternion") || node.containsKey("scale"))
            throw new IllegalArgumentException("export local matrices");
        if (node.containsKey("geometry")) {
            String name = text(node.getOrDefault("name","mesh"+parts.size()));
            Map<String,Object> ref = library.get(text(node.get("geometry")));
            if (ref == null || parts.containsKey(name) || parts.size() >= 16384)
                throw new IllegalArgumentException("unresolved or ambiguous mesh " + name);
            parts.put(name,decode(ref,m,count));
        }
        if (node.containsKey("children")) for (Object child : list(node.get("children")))
            visit(object(child),library,parts,m,count);
    }

    private static float[] decode(Map<String,Object> mesh, double[] m, int[] count) {
        Map<String,Object> data = object(mesh.get("data")), attributes = object(data.get("attributes"));
        List<?> xyz = attribute(attributes,"position",3);
        List<?> uv = attributes.containsKey("uv") ? attribute(attributes,"uv",2) : null;
        List<?> index = data.containsKey("index") ? list(object(data.get("index")).get("array")) : null;
        int vertices = xyz.size()/3, n = index == null ? vertices : index.size();
        if (n % 3 != 0 || (uv != null && uv.size()/2 != vertices) || (count[0] += n) > 3000000)
            throw new IllegalArgumentException("triangle count");
        Mesh.Buffer buffer = new Mesh.Buffer();
        for (int i = 0; i < n; i++) {
            int j = index == null ? i : integer(index.get(i));
            if (j >= vertices) throw new IllegalArgumentException("vertex index");
            double x = number(xyz.get(3*j)), y = number(xyz.get(3*j+1)), z = number(xyz.get(3*j+2));
            buffer.put(small(m[0]*x+m[4]*y+m[8]*z+m[12]), small(m[1]*x+m[5]*y+m[9]*z+m[13]),
                    small(m[2]*x+m[6]*y+m[10]*z+m[14]), uv==null ? 0 : small(number(uv.get(2*j))),
                    uv==null ? 0 : small(number(uv.get(2*j+1))));
        }
        return buffer.finish();
    }

    private static List<?> attribute(Map<String,Object> attrs, String key, int size) {
        Map<String,Object> attr = object(attrs.get(key));
        List<?> data = list(attr.get("array"));
        if (number(attr.get("itemSize")) != size || data.size() % size != 0)
            throw new IllegalArgumentException("invalid " + key);
        return data;
    }

    private static int integer(Object value) {
        double x = number(value);
        if (x < 0 || x != (int)x) throw new IllegalArgumentException("nonnegative integer required");
        return (int)x;
    }

    private static float small(double x) {
        if (!Float.isFinite((float)x)) throw new IllegalArgumentException("non-finite mesh");
        return (float)x;
    }
}
