package aero;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** One cache per resource pack. Load on the resource thread, then publish immutable models. */
public final class Assets {
    public interface Source { InputStream open(String absolutePath) throws IOException; }

    private final Source source;
    private final Map<String,Mesh> meshes = new HashMap<>();
    private final Map<String,Model> models = new HashMap<>();

    public Assets(Source source) { this.source = Objects.requireNonNull(source); }
    public static Assets of(Class<?> owner) { return new Assets(owner::getResourceAsStream); }

    /** Existing poses retain the old model until the mod replaces them. */
    public void clear() { meshes.clear(); models.clear(); }

    public Model load(String path) throws IOException { return load(path,null); }

    /** Pair /models/a.obj, a.json or a.three.json with /models/a.anim.json. */
    public Model animated(String path) throws IOException {
        int dot = path.endsWith(".three.json") ? path.length()-11 : path.lastIndexOf('.');
        if (dot <= path.lastIndexOf('/')) throw new IllegalArgumentException(path);
        return load(path,path.substring(0,dot)+".anim.json");
    }

    public Model load(String path, String animation) throws IOException {
        validate(path);
        if (animation != null) validate(animation);
        String id = path + '\0' + (animation == null ? "" : animation);
        Model model = models.get(id);
        if (model == null) {
            Mesh base = mesh(path);
            Map<String,Object> data = animation == null ? Collections.emptyMap() : Json.read(json(animation));
            if (animation != null && animation.endsWith(".bbmodel")) data = new Blockbench().bundle(data);
            Map<String,Mesh> targets = new HashMap<>();
            for (Map.Entry<String,Object> e : Json.section(data,"morph_targets").entrySet())
                targets.put(e.getKey(),mesh(Json.text(e.getValue())));
            model = new Model(base,data,targets);
            models.put(id,model);
        }
        return model;
    }

    private Mesh mesh(String path) throws IOException {
        validate(path);
        Mesh value = meshes.get(path);
        if (value == null) {
            if (path.endsWith(".obj")) {
                try (Reader input = open(path)) { value = Mesh.obj(input); }
            } else if (path.endsWith(".three.json")) value = Geometry.three(json(path));
            else if (path.endsWith(".json")) value = Geometry.block(json(path));
            else throw new IllegalArgumentException("unknown mesh " + path);
            meshes.put(path,value);
        }
        return value;
    }

    private static void validate(String path) {
        if (!path.startsWith("/") || path.contains("\\") || path.indexOf('\0') >= 0 || path.contains(":"))
            throw new IllegalArgumentException("expected absolute pack path");
        for (String part : path.substring(1).split("/",-1))
            if (part.isEmpty() || part.equals(".") || part.equals("..")) throw new IllegalArgumentException(path);
    }

    private Reader open(String path) throws IOException {
        InputStream in = source.open(path);
        if (in == null) throw new FileNotFoundException(path);
        // Some older exporters use the local code page in OBJ comments. Mesh
        // strips comments before rejecting replacement characters in records.
        java.nio.charset.CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder();
        if (path.endsWith(".obj")) decoder.onMalformedInput(java.nio.charset.CodingErrorAction.REPLACE);
        return new InputStreamReader(in,decoder);
    }

    private String json(String path) throws IOException {
        try (Reader input = open(path)) {
            StringBuilder out = new StringBuilder();
            char[] buffer = new char[8192];
            for (int n; (n = input.read(buffer)) != -1;) {
                if (out.length()+n > 16*1024*1024) throw new IOException("oversize " + path);
                out.append(buffer,0,n);
            }
            return out.toString();
        }
    }
}
