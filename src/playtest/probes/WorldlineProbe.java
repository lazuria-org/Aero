import aero.animation.Curve;
import worldline.Probe;

/** Observe a single piston in model units at a supplied tick and interpolation fraction. */
public final class WorldlineProbe implements Probe {
    private final Curve piston = new Curve(8, new int[] {0, 2, 5}, new float[] {0, 6, 6});

    @Override
    public String projection() {
        return "piston-height-v1";
    }

    @Override
    public String observe(String input) {
        String[] fields = input.split(" ", -1);
        if (fields.length != 2) throw new IllegalArgumentException("expected tick and fraction");
        return Float.toString(piston.sample(Long.parseLong(fields[0]), Float.parseFloat(fields[1])));
    }
}
