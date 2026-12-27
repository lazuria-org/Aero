import aero.animation.Curve;

/** Executes on a stock JVM, with no game or development kit on the classpath. */
public final class CurveTest {
    public static void main(String[] args) {
        int[] ticks = {0, 2, 5};
        float[] values = {0, 6, 6};
        Curve piston = new Curve(8, ticks, values);
        ticks[1] = 1;
        values[1] = 99;
        float[] half = {1.5f, 4.5f, 6, 6, 6, 5, 3, 1};
        for (int i = 0; i < 576; i++) {
            same(half[i % 8], piston.sample(i - 288, 0.5f));
        }
        same(0, piston.sample(Long.MAX_VALUE, 1));
        same(0, piston.sample(Long.MIN_VALUE, 0));
        same(6, piston.sample(1, 1));
        same(2, piston.sample(-1, 0));
        same(1, piston.sample(0, 1f / 3));
        Curve constant = new Curve(1, new int[] {0}, new float[] {-5});
        same(-5, constant.sample(-1, 0.75f));
        Curve wide = new Curve(2, new int[] {0, 1}, new float[] {-Float.MAX_VALUE, Float.MAX_VALUE});
        same(0, wide.sample(1, 0.5f));
        Curve sparse = new Curve(Integer.MAX_VALUE, new int[] {0, Integer.MAX_VALUE - 1}, new float[] {0, 10});
        same(5, sparse.sample(-1, 0.5f));
        invalid(() -> new Curve(0, new int[] {0}, new float[] {1}));
        invalid(() -> new Curve(1, new int[0], new float[0]));
        invalid(() -> new Curve(2, new int[] {1}, new float[] {1}));
        invalid(() -> new Curve(2, new int[] {0, 1}, new float[] {1}));
        invalid(() -> new Curve(2, new int[] {0, 2}, new float[] {1, 2}));
        invalid(() -> new Curve(3, new int[] {0, 1, 1}, new float[] {1, 2, 3}));
        invalid(() -> new Curve(3, new int[] {0, 2, 1}, new float[] {1, 2, 3}));
        invalid(() -> new Curve(1, new int[] {0}, new float[] {Float.NaN}));
        invalid(() -> new Curve(1, new int[] {0}, new float[] {Float.POSITIVE_INFINITY}));
        invalid(() -> piston.sample(1, Float.NaN));
        invalid(() -> piston.sample(1, -0.01f));
        invalid(() -> piston.sample(1, 1.01f));
        System.out.println("Curve tests passed, including 576 CPU samples across eight phases");
    }

    private static void same(float expected, float value) {
        if (expected != value) throw new AssertionError("expected " + expected + ", got " + value);
    }

    private static void invalid(Runnable input) {
        try {
            input.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("invalid input accepted");
    }
}
