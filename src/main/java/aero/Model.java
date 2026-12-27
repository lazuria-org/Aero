package aero;

import java.util.*;
import static aero.Json.*;

/** Immutable mesh and named animation bundle. One pose per independent playback clock. */
public final class Model {
    final float[][] vertices;
    final String[] names;
    final int[] parents, drawOrder;
    final double[][] pivots;
    private final Map<String,Clip> clips = new LinkedHashMap<>();
    private final Map<String,String> morphs = new LinkedHashMap<>();

    public Model(Mesh mesh) { this(mesh, "{}"); }

    public Model(Mesh mesh, String animationJson) {
        Map<String,Object> input = read(animationJson);
        Map<String,Object> piv = section(input,"pivots"), tree = section(input,"childMap");
        Map<String,Object> animations = section(input,"animations");
        Set<String> all = new LinkedHashSet<>(mesh.names());
        all.addAll(piv.keySet());
        all.addAll(tree.keySet());
        for (Object animation : animations.values()) all.addAll(section(object(animation),"bones").keySet());
        Map<String,Integer> order = new LinkedHashMap<>();
        for (String name : all) visit(name,tree,order,new HashSet<>());
        names = order.keySet().toArray(new String[0]);
        parents = new int[names.length];
        // Compute parent matrices first, but keep the asset's submission order.
        drawOrder = new int[mesh.names().size()];
        int position = 0;
        for (String part : mesh.names()) drawOrder[position++] = order.get(part);
        pivots = new double[names.length][3];
        vertices = new float[names.length][];
        for (int i = 0; i < names.length; i++) {
            String name = names[i];
            parents[i] = tree.containsKey(name) ? order.get(text(tree.get(name))) : -1;
            if (piv.containsKey(name)) {
                pivots[i] = vector(piv.get(name),3);
                for (int j = 0; j < 3; j++) pivots[i][j] /= 16;
            }
            vertices[i] = mesh.parts.get(name);
        }
        animations.forEach((name,def) -> clips.put(name,new Clip(object(def),order)));
        section(input,"morph_targets").forEach((key,value) -> morphs.put(key,text(value)));
    }

    private static void visit(String name, Map<String,Object> parents, Map<String,Integer> out,
                              Set<String> stack) {
        if (out.containsKey(name)) return;
        if (!stack.add(name) || stack.size() > 128 || name.isEmpty())
            throw new IllegalArgumentException("invalid parent chain at " + name);
        if (parents.containsKey(name)) visit(text(parents.get(name)),parents,out,stack);
        if (out.size() >= 16384) throw new IllegalArgumentException("too many bones");
        out.put(name,out.size());
    }

    public Map<String,String> morphTargets() { return Collections.unmodifiableMap(morphs); }
    public Set<String> animations() { return Collections.unmodifiableSet(clips.keySet()); }
    public Clip clip(String key) {
        Clip clip = clips.get(key);
        if (clip == null) throw new IllegalArgumentException("unknown animation " + key);
        return clip;
    }

    public Pose pose() { return new Pose(this, null); }
    /** The caller resolves a target from its own resource pack. Vertex order must match. */
    public Pose pose(Mesh target) { return new Pose(this, Objects.requireNonNull(target)); }
}
