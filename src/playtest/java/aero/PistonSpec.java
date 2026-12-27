package aero;

import aero.animation.Curve;
import org.lazuria.playtest.PlaytestSpec;

import static org.lazuria.playtest.Expect.expect;
import static org.lazuria.playtest.Playtest.test;

/** A mod author sampling the published channel at render time. No game runtime required. */
public final class PistonSpec extends PlaytestSpec {
    @Override protected void define() {
        Curve piston = new Curve(8, new int[] {0, 2, 5}, new float[] {0, 6, 6});

        test("extends, holds at six units and returns to rest", () -> {
            expect(piston.sample(1, 0.5f)).toEqual(4.5f);
            expect(piston.sample(4, 0.5f)).toEqual(6f);
            expect(piston.sample(7, 0.5f)).toEqual(1f);
            expect(piston.sample(8, 0)).toEqual(0f);
        });

        test("two machines share a curve without changing each other's phase", () -> {
            float first = piston.sample(0, 0.5f);
            expect(piston.sample(5, 0.5f)).toEqual(5f);
            expect(piston.sample(0, 0.5f)).toEqual(first);
        });

        test("skipping a whole cycle preserves the pose across tick zero", () -> {
            expect(piston.sample(-1, 0.75f)).toEqual(0.5f);
            expect(piston.sample(7, 0.75f)).toEqual(0.5f);
        });
    }
}
