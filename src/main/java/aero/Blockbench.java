package aero;

import java.util.*;
import static aero.Json.*;

/** Adapt numeric Blockbench authoring data directly into the normal clip reader. */
final class Blockbench {
    private final Map<String,Map<String,Object>> groups = new HashMap<>();
    private final Map<String,String> parts = new HashMap<>();
    private final Map<String,Object> parents = new LinkedHashMap<>(), pivots = new LinkedHashMap<>();
    private final Set<String> visited = new HashSet<>();

    Map<String,Object> bundle(Map<String,Object> root) {
        for (Object entry : rows(root,"groups")) {
            Map<String,Object> group = object(entry);
            unique(groups,text(group.get("uuid")),group);
        }
        for (Object entry : rows(root,"elements")) {
            Map<String,Object> element = object(entry);
            unique(parts,text(element.get("uuid")),text(element.get("name")));
        }
        visit(rows(root,"outliner"),null);
        Map<String,Object> clips = new LinkedHashMap<>();
        for (Object entry : list(root.get("animations"))) {
            Map<String,Object> source = object(entry);
            Map<String,Object> clip = new LinkedHashMap<>(), bones = new LinkedHashMap<>();
            unique(clips,text(source.get("name")),clip);
            clip.put("length",numeric(source.get("length")));
            clip.put("loop",source.getOrDefault("loop","once"));
            clip.put("bones",bones);
            section(source,"animators").forEach((id,animator) -> {
                Map<String,Object> spec = object(animator);
                List<?> frames = rows(spec,"keyframes");
                if (frames.isEmpty()) return;
                if (!"bone".equals(spec.getOrDefault("type","bone")))
                    throw new IllegalArgumentException("expected numeric bone tracks for " + id);
                String name = groups.containsKey(id) ? text(groups.get(id).get("name")) : text(spec.get("name"));
                unique(bones,name,channels(frames));
            });
        }
        Map<String,Object> result = new LinkedHashMap<>();
        result.put("pivots",pivots);
        result.put("childMap",parents);
        result.put("animations",clips);
        return result;
    }

    private void visit(List<?> nodes, String parent) {
        for (Object value : nodes) {
            if (value instanceof String) {
                String part = parts.get(value);
                if (part == null) throw new IllegalArgumentException("missing element " + value);
                if (parent != null && !part.equals(parent)) unique(parents,part,parent);
                continue;
            }
            Map<String,Object> node = object(value);
            String id = text(node.get("uuid"));
            if (!visited.add(id)) throw new IllegalArgumentException("duplicate group " + id);
            Map<String,Object> group = groups.getOrDefault(id,node);
            groups.put(id,group);
            String name = text(group.get("name"));
            unique(pivots,name,group.getOrDefault("origin",Arrays.asList(0.0,0.0,0.0)));
            if (parent != null) unique(parents,name,parent);
            visit(rows(node,"children"),name);
        }
    }

    private static Map<String,Map<String,Object>> channels(List<?> frames) {
        Map<String,Map<String,Object>> out = new LinkedHashMap<>();
        for (Object frame : frames) {
            Map<String,Object> key = object(frame);
            String channel = text(key.get("channel"));
            List<?> points = list(key.get("data_points"));
            if (points.size()!=1) throw new IllegalArgumentException("one numeric point required");
            Map<String,Object> data = object(points.get(0));
            Map<String,Object> item = new LinkedHashMap<>();
            item.put("value",Arrays.asList(numeric(data.get("x")),numeric(data.get("y")),numeric(data.get("z"))));
            item.put("interp",key.getOrDefault("interpolation","linear"));
            unique(out.computeIfAbsent(channel,k -> new LinkedHashMap<>()),
                    Double.toString(numeric(key.get("time"))),item);
        }
        return out;
    }

    private static double numeric(Object v) {
        double result = v instanceof String ? Double.parseDouble(text(v)) : number(v);
        if (!Double.isFinite(result)) throw new IllegalArgumentException("numeric key required");
        return result;
    }

    private static List<?> rows(Map<String,Object> map, String name) {
        return list(map.getOrDefault(name,Collections.emptyList()));
    }

    private static <T> void unique(Map<String,T> map, String name, T value) {
        if (name.isEmpty() || map.put(name,value)!=null) throw new IllegalArgumentException("ambiguous " + name);
    }
}
