package aero;

import java.util.*;
import static aero.Json.*;

/** A named, immutable animation with a timeline in seconds. */
public final class Clip {
    public interface Listener {
        void emit(double time, String kind, String name, String locator);
    }
    private static final class Event {
        final double at;
        final String kind, name, locator;
        Event(double at, String kind, Map<String,Object> map) {
            fields(map,"name","locator");
            this.at = at;
            this.kind = kind;
            this.name = text(map.get("name"));
            this.locator = text(map.getOrDefault("locator",""));
            if (kind.isEmpty() || name.isEmpty()) throw new IllegalArgumentException("empty event");
        }
    }

    private static final List<String> CHANNELS =
        Arrays.asList("position","rotation","scale","uv_offset","uv_scale");
    final Track[][] tracks;
    private final Event[] events;
    private final boolean loop;
    final boolean once;
    private final double length;

    Clip(Map<String,Object> def, Map<String,Integer> names) {
        fields(def,"length","loop","bones","keyframes");
        length = number(def.get("length"));
        if (length <= 0) throw new IllegalArgumentException("positive clip length required");
        Object repeat = def.getOrDefault("loop",false);
        loop = "loop".equals(repeat) || Boolean.TRUE.equals(repeat);
        once = "play_once".equals(repeat) || "once".equals(repeat);
        if (!loop && !once && !Boolean.FALSE.equals(repeat) && !"hold".equals(repeat)
                && !"hold_on_last_frame".equals(repeat))
            throw new IllegalArgumentException("loop mode " + repeat);
        tracks = new Track[names.size()][];
        section(def,"bones").forEach((bone,channels) -> {
            Track[] row = new Track[CHANNELS.size()];
            object(channels).forEach((key, value) -> {
                int channel = CHANNELS.indexOf(key);
                if (channel < 0) throw new IllegalArgumentException("channel " + key);
                row[channel] = new Track(value,length,channel == 1);
            });
            tracks[names.get(bone)] = row;
        });
        List<Event> list = new ArrayList<>();
        section(def,"keyframes").forEach((kind,timeline) ->
            object(timeline).forEach((key,value) -> {
                double at = Double.parseDouble(key);
                if (!(at >= 0 && at <= length)) throw new IllegalArgumentException("event time " + at);
                Event event = new Event(at,kind,object(value));
                if (!event.locator.isEmpty() && !names.containsKey(event.locator))
                    throw new IllegalArgumentException("unknown locator " + event.locator);
                list.add(event);
            }));
        list.sort(Comparator.comparingDouble(e -> e.at));
        events = list.toArray(new Event[0]);
    }

    public double length() { return length; }
    public boolean looping() { return loop; }

    void start(Listener listener) {
        for (Event e : events) if (e.at == 0) listener.emit(0,e.kind,e.name,e.locator);
    }

    double local(double time) {
        if (!Double.isFinite(time)) throw new IllegalArgumentException("invalid clock");
        if (!loop) return Math.max(0, Math.min(length, time));
        double t = time % length;
        return t < 0 ? t + length : t;
    }

    /** Explicit delivery in (after, through]. Drawing a pose never fires events. */
    public void events(double after, double through, Listener listener) {
        if (!Double.isFinite(after) || !Double.isFinite(through) || through < after)
            throw new IllegalArgumentException("invalid interval");
        if (events.length == 0 || through == after) return;
        double start = loop ? Math.floor(after/length) : 0;
        double stop = loop ? Math.floor(through/length) : 0;
        if (!Double.isFinite(start) || !Double.isFinite(stop) || Math.abs(start) > 1e14 ||
                stop-start > 4096 || (stop-start+1)*events.length > 1000000)
            throw new IllegalArgumentException("split the event interval");
        for (long k = (long)start; k <= (long)stop; k++) {
            for (Event e : events) {
                double time = e.at == length ? (k+1)*length : k*length + e.at;
                if (time > after && time <= through) listener.emit(time,e.kind,e.name,e.locator);
            }
        }
    }
}
