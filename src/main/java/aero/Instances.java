package aero;

import java.util.Objects;

/** Render-thread cache for repeated machines. Retains at most the requested number of clocks. */
public final class Instances {
    public interface Target { void draw(Pose pose, double x, double y, double z); }
    public interface Visibility { boolean visible(double x, double y, double z); }

    private static final class Slot {
        final Pose pose;
        Clip clip;
        double phase;
        long age;
        Slot(Model model) { pose = model.pose(); }
    }

    private final Model model;
    private final Slot[] slots;
    private Pose distant;
    private double detail = Double.POSITIVE_INFINITY, limit = Double.POSITIVE_INFINITY;
    private Visibility visibility;
    private long clock;
    private int sampled, drawn, culled;

    public Instances(Model model, int phases) {
        this.model = Objects.requireNonNull(model);
        if (phases < 1 || phases > 4096) throw new IllegalArgumentException("phase capacity");
        slots = new Slot[phases];
        for (int i=0; i<phases; i++) slots[i] = new Slot(model);
    }

    /** Draw an authored rest mesh from detailDistance through maxDistance, in blocks. */
    public Instances distance(double detailDistance, double maxDistance, Model rest) {
        if (!(detailDistance >= 0 && maxDistance >= detailDistance && Double.isFinite(maxDistance)))
            throw new IllegalArgumentException("distance bands");
        distant = Objects.requireNonNull(rest).pose();
        detail = detailDistance*detailDistance;
        limit = maxDistance*maxDistance;
        return this;
    }

    public void begin() { begin(null); }
    public void begin(Visibility test) {
        sampled = drawn = culled = 0;
        visibility = test;
    }
    public int sampled() { return sampled; }
    public int drawn() { return drawn; }
    public int culled() { return culled; }

    /** Camera-relative origin. The target consumes a borrowed pose synchronously. */
    public void draw(Target target, String animation, double seconds, double x, double y, double z) {
        double d = x*x+y*y+z*z;
        if (!Double.isFinite(d)) throw new IllegalArgumentException("invalid position");
        if (d > limit || (visibility != null && !visibility.visible(x,y,z))) {
            culled++;
            return;
        }
        Pose pose = d >= detail ? distant : borrow(animation,seconds);
        target.draw(pose,x,y,z);
        drawn++;
    }

    private Pose borrow(String name, double time) {
        Clip clip = model.clip(name);
        double phase = clip.local(time);
        Slot oldest = slots[0];
        for (Slot slot : slots) {
            if (slot.clip == clip && slot.phase == phase) {
                slot.age = ++clock;
                return slot.pose;
            }
            if (slot.age < oldest.age) oldest = slot;
        }
        oldest.clip = null;
        oldest.pose.sample(name,time);
        oldest.phase = phase;
        oldest.clip = clip;
        oldest.age = ++clock;
        sampled++;
        return oldest.pose;
    }
}
