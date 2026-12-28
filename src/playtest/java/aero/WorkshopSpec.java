package aero;

import java.io.StringReader;
import org.lazuria.playtest.PlaytestSpec;
import static org.lazuria.playtest.Playtest.test;
import static org.lazuria.playtest.Expect.expect;

public final class WorkshopSpec extends PlaytestSpec {
    @Override protected void define() {
        test("partial tick gives the same socket on both render passes", () -> {
            Animator press = press().pose().animator().play("lift",0);
            press.advance(.5,null);
            double[] xyz = new double[3];
            for (int pass=0; pass<2; pass++) {
                press.frame(.25).apply().locate("root",xyz);
                expect(xyz[1]).toEqual(.75);
            }
            expect(press.time()).toEqual(.5);
        });
        test("rear row is outside the visible volume and never sampled", () -> {
            Instances row = new Instances(press(),2);
            row.begin((x,y,z) -> z>0);
            int[] hits = {0};
            for (int i=-9; i<=9; i++) row.draw((pose,x,y,z) -> hits[0]++,"lift",i*.5,0,0,i);
            expect(hits[0]).toEqual(9);
            expect(row.sampled()).toEqual(2);
            expect(row.culled()).toEqual(10);
        });
    }

    private static Model press() {
        try {
            return new Model(Mesh.obj(new StringReader("v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3\n")),
                "{\"animations\":{\"lift\":{\"length\":1,\"loop\":true,\"bones\":{\"root\":"+
                "{\"position\":{\"0\":[0,0,0],\"1\":[0,16,0]}}}}}}");
        } catch (java.io.IOException e) { throw new AssertionError(e); }
    }
}
