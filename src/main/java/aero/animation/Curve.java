package aero.animation;

/**
 * Immutable looping linear channel. Each key gives a value at a whole tick.
 * The last segment returns to the first value at the end of the period.
 */
public final class Curve {
    private final int period;
    private final int[] ticks;
    private final float[] values;

    public Curve(int period, int[] ticks, float[] values) {
        if (period <= 0 || ticks.length == 0 || ticks.length != values.length) {
            throw new IllegalArgumentException("a positive period and paired keys are required");
        }
        this.period = period;
        this.ticks = ticks.clone();
        this.values = values.clone();
        for (int i = 0; i < this.ticks.length; i++) {
            int tick = this.ticks[i];
            if ((i == 0 ? tick != 0 : tick <= this.ticks[i - 1]) || tick >= period) {
                throw new IllegalArgumentException("keys must start at zero and increase inside the period");
            }
            if (!Float.isFinite(this.values[i])) throw new IllegalArgumentException("non-finite key");
        }
    }

    /** Fraction is in [0,1]. Reduce the whole tick before interpolation to preserve long timelines. */
    public float sample(long tick, float fraction) {
        if (!(fraction >= 0 && fraction <= 1)) throw new IllegalArgumentException("invalid fraction");
        long local = Math.floorMod(tick, (long) period);
        if (fraction == 1) {
            local = (local + 1) % period;
            fraction = 0;
        }

        int left = 0, right = ticks.length;
        while (left + 1 < right) {
            int middle = (left + right) >>> 1;
            if (ticks[middle] <= local) left = middle;
            else right = middle;
        }

        int end = right == ticks.length ? period : ticks[right];
        double a = values[left], b = values[right == ticks.length ? 0 : right];
        double progress = (local - ticks[left] + (double) fraction) / (end - ticks[left]);
        return (float) (a + (b - a) * progress);
    }
}
