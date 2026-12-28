import aero.*;
import java.io.StringReader;
import java.nio.FloatBuffer;
import java.util.Random;

/** Synthetic 16-floor scene. No save, game, GPU, or screen timing is implied. */
public final class Experiment implements Batch.Target {
    private static final String OBJ = "o piston\nv 0 0 0\nv 1 0 0\nv 0 1 0\nvt 0 0\nvt 1 0\nvt 0 1\nf 1/1 2/2 3/3\n";
    private static final String CLIP = "{\"animations\":{\"lift\":{\"length\":8,\"loop\":\"loop\"," +
            "\"bones\":{\"piston\":{\"position\":{\"0\":[0,0,0],\"4\":[0,16,0],\"8\":[0,0,0]}}}}}}";
    private final int[] offsets = new int[576];
    private final Pose[] separate = new Pose[576];
    private final Instances instances;
    private final boolean sparse;
    private final Batch batch;
    private long hash;
    private static volatile long escape;

    private Experiment(int seed, boolean sparse) throws Exception {
        this.sparse = sparse;
        Model machine = new Model(Mesh.obj(new StringReader(OBJ)),CLIP);
        Random source = new Random(seed);
        for (int i=0; i<separate.length; i++) {
            separate[i] = machine.pose();
            offsets[i] = source.nextInt(8);
        }
        instances = new Instances(machine,8);
        batch = new Batch(71,this);
    }

    private void add(float x, float y, float z, float u, float v, float nx, float ny, float nz) {
        hash = hash * 31 + Float.floatToIntBits(x);
        hash = hash * 31 + Float.floatToIntBits(y);
        hash = hash * 31 + Float.floatToIntBits(z);
        hash = hash * 31 + Float.floatToIntBits(u);
        hash = hash * 31 + Float.floatToIntBits(v);
        hash = hash * 31 + Float.floatToIntBits(nx);
        hash = hash * 31 + Float.floatToIntBits(ny);
        hash = hash * 31 + Float.floatToIntBits(nz);
    }

    public void triangles(FloatBuffer vertices, int count) {
        if (count*8 != vertices.remaining()) throw new AssertionError();
        while (vertices.hasRemaining()) {
            float u = vertices.get(), v = vertices.get();
            float nx = vertices.get(), ny = vertices.get(), nz = vertices.get();
            add(vertices.get(),vertices.get(),vertices.get(),u,v,nx,ny,nz);
        }
    }

    private boolean shown(int machine, int frame) {
        return !sparse || (machine+frame)%11 == 0;
    }

    private long answer(int frame) {
        hash = 1;
        for (int i=0; i<576; i++) if (shown(i,frame)) {
            int phase = (frame + offsets[i]) & 7;
            float lift = (phase <= 4 ? phase : 8-phase)*0.25f;
            float x = (i%6)-18, y = i/36+lift, z = (i/6)%6;
            add(x,y,z,0,0,0,0,1);
            add(x+1,y,z,1,0,0,0,1);
            add(x,y+1,z,0,1,0,0,1);
        }
        return hash;
    }

    private long draw(int frame, boolean fast, boolean broken) {
        hash = 1;
        instances.begin();
        batch.begin();
        for (int i=0; i<576; i++) if (shown(i,frame)) {
            int offset = offsets[i];
            int floor = i/36 + (broken && i<36 ? 1 : 0);
            if (fast) instances.draw(batch,"lift",frame+offset,(i%6)-18,floor,(i/6)%6);
            else separate[i].sample("lift",frame+offset).draw(batch,(i%6)-18,floor,(i/6)%6);
        }
        batch.end();
        return hash;
    }

    public static void main(String[] args) throws Exception {
        boolean sparse = args[2].equals("sparse");
        if (!sparse && !args[2].equals("tower")) throw new IllegalArgumentException(args[2]);
        Experiment scene = new Experiment(Integer.parseInt(args[1]), sparse);
        if (args[0].equals("chamber")) {
            Random rng = new Random(Integer.parseInt(args[1]));
            for (int i=0; i<128; i++) {
                long misses = 0, caught = 0;
                for (int j=0; j<16; j++) {
                    int frame = rng.nextInt(2000000) - 1000000;
                    long expected = scene.answer(frame);
                    if (expected != scene.draw(frame,true,false)) misses++;
                    if (expected != scene.draw(frame,true,true)) caught++;
                }
                System.out.println(i + "\t0\t" + misses + "\t" + caught);
            }
        } else {
            boolean fast = args[0].equals("candidate");
            for (int frame = -1500; frame < 101; frame++) {
                long start = System.nanoTime();
                long checksum = scene.draw(frame,fast,false);
                long elapsed = System.nanoTime() - start;
                escape = checksum;
                if (frame >= 0) System.out.println(frame + "\t" + elapsed + "\t" + Long.toUnsignedString(checksum));
            }
        }
    }
}
