package aero;

import org.lazuria.playtest.PlaytestSpec;
import static org.lazuria.playtest.Expect.expect;
import static org.lazuria.playtest.Playtest.test;

public final class ModelSpec extends PlaytestSpec {
    @Override protected void define() {
        String block = "{\"elements\":[{\"from\":[0,0,0],\"to\":[16,16,16]," +
            "\"faces\":{\"up\":{\"uv\":[0,0,16,16]}}}]}";
        Pose tile = new Model(Geometry.block(block)).pose();

        test("576 machines on 16 floors share one pose", () -> {
            Batch batch = new Batch(256,(data,n) -> expect(data.remaining()).toEqual(8*n));
            batch.begin();
            for (int y = 0; y < 16; y++)
                for (int i = 0; i < 36; i++) tile.draw(batch,i%6,y,i/6);
            batch.end();
            expect(batch.vertices()).toEqual(3456);
            expect(batch.draws()).toEqual(5);
        });

        test("an empty frame forgets the previous counters without a clock", () -> {
            Batch batch = new Batch(2,(data,n) -> {});
            batch.begin();
            tile.draw(batch,0,0,0);
            batch.end();
            batch.begin();
            batch.end();
            expect(batch.vertices()).toEqual(0);
            expect(batch.draws()).toEqual(0);
        });
    }
}
