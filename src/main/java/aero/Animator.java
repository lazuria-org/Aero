package aero;

import java.util.Objects;

/** Advance on simulation updates. Render any number of times between them. All times in seconds. */
public final class Animator {
    private final Pose pose;
    private double[][] source;
    private Clip clip;
    private String name;
    private double time, duration;
    private boolean pending;
    private long ticks;
    private double origin;

    Animator(Pose pose) { this.pose = pose; }

    public String animation() { return name; }
    public double time() { return time; }
    public boolean finished() { return clip != null && !clip.looping() && time >= clip.length(); }

    /** Replay the current animation, including events at time zero. */
    public Animator restart() {
        if (clip == null) throw new IllegalStateException("choose an animation first");
        seek(name,0);
        pending = true;
        return this;
    }

    /** Idempotent so the caller can choose a state on every tick. */
    public Animator play(String animation, double fade) {
        if (fade < 0 || !Double.isFinite(fade)) throw new IllegalArgumentException("fade");
        if (Objects.equals(animation,name) && clip != null) return this;
        Clip next = pose.model.clip(animation);
        if (fade > 0) {
            double[][] v = frame(0).values;
            if (source == null) source = new double[v.length][15];
            for (int i=0; i<v.length; i++) System.arraycopy(v[i],0,source[i],0,15);
        }
        duration = fade;
        origin = time = 0;
        ticks = 0;
        name = animation;
        clip = next;
        pending = true;
        return this;
    }

    /** Restore a clock, dropping the fade and any events at or before this point. */
    public Animator seek(String animation, double seconds) {
        check(seconds);
        clip = pose.model.clip(animation);
        name = animation;
        origin = time = seconds;
        ticks = 0;
        duration = 0;
        pending = false;
        return this;
    }

    public Animator advance(double seconds, Clip.Listener listener) {
        check(seconds);
        advanceTo(time+seconds,listener);
        origin = time;
        ticks = 0;
        return this;
    }

    /** Exact 20 Hz tick count without accumulating binary 0.05 increments. */
    public Animator tick(Clip.Listener listener) {
        advanceTo(origin+(ticks+1)/20.0,listener);
        ticks++;
        return this;
    }

    public Mixer partial(float fraction) {
        if (!(fraction>=0 && fraction<=1)) throw new IllegalArgumentException("partial tick");
        return frame(fraction/20.0);
    }

    private void advanceTo(double end, Clip.Listener listener) {
        check(end);
        if (clip == null) throw new IllegalStateException("choose an animation first");
        if (listener != null) {
            if (pending) clip.start(listener);
            clip.events(time,end,listener);
        }
        pending = false;
        time = end;
    }

    public Mixer frame(double ahead) {
        check(ahead);
        double now = time+ahead;
        check(now);
        Mixer mix = pose.mix();
        if (clip != null && !(clip.once && now >= clip.length())) mix.base(clip,clip.local(now));
        if (now < duration) mix.fade(source,1-now/duration);
        return mix;
    }

    private static void check(double t) {
        if (!Double.isFinite(t) || t < 0) throw new IllegalArgumentException("animation time");
    }
}
