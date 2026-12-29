import aero.*;
import java.io.*;
import java.util.*;

public final class ModelTest {
    private static final String TRI = "o arm\nv 1 0 0\nv 0 1 0\nv 0 0 0\nvt 0.5 1\nf -3/1 -2/1 -1/1\n";
    private static final String RIG =
        "{\"childMap\":{\"arm\":\"base\"},\"pivots\":{\"arm\":[8,0,0]}," +
        "\"animations\":{\"turn\":{\"length\":2,\"loop\":\"loop\",\"bones\":{" +
        "\"base\":{\"position\":{\"0\":[16,0,0]}},\"arm\":{\"rotation\":{\"0\":[0,0,0],\"2\":[0,0,180]}," +
        "\"uv_offset\":{\"0\":[0.5,0,0]}}},\"keyframes\":{\"sound\":{\"0\":{\"name\":\"start\"}," +
        "\"1\":{\"name\":\"end\",\"locator\":\"arm\"}}}}}}";

    private static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    private static void near(double found, double expected) {
        if (!(Math.abs(found-expected)<1e-5)) throw new AssertionError(found + " != " + expected);
    }
    private static void invalid(Runnable r) {
        try { r.run(); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("accepted malformed input");
    }
    private static float[] first(Pose pose) {
        float[][] seen = new float[1][];
        pose.draw((name,data,x,y,z) -> seen[0] = data.clone(),0,0,0);
        return seen[0];
    }
    private static void batches(int capacity) {
        // Straddle both the transfer boundary and the consumer's draw boundary.
        int total = capacity * 2 + 1;
        int[] seen = {0};
        Batch batch = new Batch(capacity,(data,n) -> {
            check(data.isReadOnly() && data.isDirect() && data.remaining() == n*8);
            check(n == Math.min(capacity,total-seen[0])*3);
            while (data.hasRemaining()) {
                int i = seen[0]++;
                for (int k = 0; k < 3; k++) {
                    check(data.get() == i && data.get() == k);
                    check(data.get() == 0 && data.get() == 0 && data.get() == (i%2 == 0 ? 1 : 0));
                    check(data.get() == i + (k == 1 ? 1 : 0));
                    check(data.get() == -1 + (k == 2 && i%2 == 0 ? 1 : 0));
                    check(data.get() == .5f);
                }
            }
        });
        float[] triangle = {0,0,0,0,0, 1,0,0,0,1, 0,1,0,0,2};
        batch.begin();
        batch.draw("discard",triangle,-1,0,0);
        batch.cancel();
        batch.begin();
        for (int i = 0; i < total; i++) {
            triangle[3] = triangle[8] = triangle[13] = i;
            triangle[11] = 1 - i%2;
            batch.draw("part",triangle,i,-1,.5);
        }
        batch.end();
        check(seen[0] == total && batch.draws() == 3 && batch.vertices() == total*3);
    }

    public static void main(String[] args) throws Exception {
        for (int capacity : new int[]{1,255,256,257,513,4096}) batches(capacity);
        Mesh triangle = Mesh.obj(new StringReader(TRI));
        Mesh target = Mesh.obj(new StringReader(TRI.replace("v 1 0","v 3 0")));
        Model model = new Model(triangle,RIG);
        Pose pose = model.pose();
        String order = TRI + "o base\nf 1 2 3\n";
        List<String> drawn = new ArrayList<>();
        new Model(Mesh.obj(new StringReader(order)),RIG).pose()
            .draw((name,data,x,y,z) -> drawn.add(name),0,0,0);
        check(drawn.equals(Arrays.asList("arm","base")));
        float[] one = first(pose.sample("turn",1));
        near(one[0],1.5); near(one[1],0.5); near(one[3],1);
        check(Arrays.equals(one,first(pose.sample("turn",-1))));
        near(first(model.pose(target).sample("turn",0,0.5))[0],3);
        near(first(pose.rest())[0],1);
        List<String> events = new ArrayList<>();
        model.clip("turn").events(0,4,(t,k,n,l) -> events.add(n));
        check(events.equals(Arrays.asList("end","start","end","start")));
        invalid(() -> new Model(triangle,"{\"childMap\":{\"arm\":\"base\",\"base\":\"arm\"}}"));
        invalid(() -> new Model(triangle,"{\"x\":0,\"x\":1}"));
        invalid(() -> new Model(triangle,RIG.replace("180","1e999")));
        invalid(() -> pose.sample("turn",Double.NaN));
        invalid(() -> pose.sample("turn",1,-1));
        String block = "{\"elements\":[{\"name\":\"arm\",\"from\":[0,0,0],\"to\":[16,16,16]," +
                "\"faces\":{\"up\":{\"uv\":[0,0,16,16]}}}]}";
        Mesh top = Geometry.block(block);
        check(top.vertices() == 6);
        invalid(() -> model.pose(top));
        String scene = "{\"geometries\":[{\"uuid\":\"tri\",\"data\":{\"attributes\":{" +
                "\"position\":{\"itemSize\":3,\"array\":[0,0,0,1,0,0,0,1,0]}},\"index\":{\"array\":[1,2,0]}}}]," +
                "\"object\":{\"matrix\":[1,0,0,0,0,1,0,0,0,0,1,0,7,0,0,1],\"children\":[{\"geometry\":\"tri\"}]}}";
        near(first(new Model(Geometry.three(scene)).pose())[0],8);
        invalid(() -> Geometry.three(scene.replace("1,2,0","1,3,0")));
        int[] draws = {0};
        Batch batch = new Batch(1,(data,n) -> {
            check(n == 3 && data.isDirect() && data.isReadOnly() && data.remaining() == 24);
            near(data.get(3),1); near(data.get(6),3);
            draws[0]++;
        });
        batch.begin();
        new Model(top).pose().draw(batch,0,2,0);
        batch.end();
        check(draws[0] == 2 && batch.draws() == 2 && batch.vertices() == 6);
        batch.begin();
        batch.end();
        check(batch.draws() == 0 && batch.vertices() == 0);
        System.out.println("Geometry, hierarchy, playback, morph, events, batch and cold reset passed");
    }
}
