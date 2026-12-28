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
    private final Map<String,Integer> indices;
    private final Map<String,Mesh> targets;
    private final int count;
    private final Bounds bounds;

    public Model(Mesh mesh) { this(mesh, "{}"); }

    public Model(Mesh mesh, String animationJson) {
        this(mesh,read(animationJson),Collections.emptyMap());
    }

    Model(Mesh mesh, Map<String,Object> input, Map<String,Mesh> targets) {
        fields(input,"format_version","pivots","childMap","animations","morph_targets");
        Object version = input.getOrDefault("format_version","1.0");
        if (!"1.0".equals(version) && !"1.1".equals(version))
            throw new IllegalArgumentException("animation version " + version);
        this.targets = new HashMap<>(targets);
        count = mesh.vertices();
        bounds = new Bounds(mesh);
        Map<String,Object> piv = section(input,"pivots"), tree = section(input,"childMap");
        Map<String,Object> animations = section(input,"animations");
        Set<String> all = new LinkedHashSet<>(mesh.names());
        all.addAll(piv.keySet());
        all.addAll(tree.keySet());
        for (Object animation : animations.values()) all.addAll(section(object(animation),"bones").keySet());
        Map<String,Integer> order = new LinkedHashMap<>();
        for (String name : all) visit(name,tree,order,new HashSet<>());
        indices = Collections.unmodifiableMap(order);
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
        if ((long)animations.size()*names.length > 4000000L)
            throw new IllegalArgumentException("too many animation channels");
        animations.forEach((name,def) -> {
            if (name.isEmpty()) throw new IllegalArgumentException("empty clip name");
            clips.put(name,new Clip(object(def),order));
        });
        section(input,"morph_targets").forEach((key,value) -> morphs.put(key,text(value)));
        for (Mesh to : targets.values()) checkTarget(to);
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
    public Set<String> bones() { return indices.keySet(); }
    public int vertices() { return count; }
    public Bounds bounds() { return bounds; }

    int index(String bone) {
        Integer i = indices.get(bone);
        if (i == null) throw new IllegalArgumentException("unknown bone " + bone);
        return i;
    }

    void checkTarget(Mesh target) {
        if (target.names().size() != drawOrder.length) throw new IllegalArgumentException("morph parts");
        for (int i : drawOrder) {
            float[] to = target.parts.get(names[i]);
            if (to == null || to.length != vertices[i].length)
                throw new IllegalArgumentException("incompatible morph " + names[i]);
        }
    }

    /** Resolve an authored target loaded by Assets. */
    public Pose morph(String name) {
        Mesh target = targets.get(name);
        if (target == null) throw new IllegalArgumentException("unbound morph " + name);
        return pose(target);
    }
    /** The caller resolves a target from its own resource pack. Vertex order must match. */
    public Pose pose(Mesh target) { return new Pose(this, Objects.requireNonNull(target)); }
}
