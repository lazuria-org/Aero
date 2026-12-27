import aero.*;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;

/** Use an explicitly supplied local resource folder, never fetch or bundle a mod. */
public final class Consumer {
    private static Mesh mesh(Path file) throws IOException {
        try (Reader r = Files.newBufferedReader(file, StandardCharsets.ISO_8859_1)) {
            return Mesh.obj(r);
        }
    }
    /** Compare all submitted floats, one instance at a time, without retaining a world. */
    private static void tower(Model model, int vertices) {
        float[] expected = new float[vertices*8];
        int[] next = {0};
        Batch reference = new Batch(127,(bytes,n) -> {
            bytes.get(expected,next[0],n*8);
            next[0] += n*8;
        });
        Batch optimized = new Batch(1024,(bytes,n) -> {
            while (bytes.hasRemaining()) {
                if (Float.floatToIntBits(bytes.get()) != Float.floatToIntBits(expected[next[0]++]))
                    throw new AssertionError("different triangle stream");
            }
        });
        Pose[] groups = new Pose[8];
        for (int j=0; j<groups.length; j++) groups[j] = model.pose();
        Pose independent = model.pose();
        for (int i=0; i<576; i++) {
            int phase = (i*5)%8;
            double t = phase * model.clip("working").length()/8;
            next[0] = 0;
            reference.begin();
            independent.sample("working",t).draw(reference,i%6,i/36,(i/6)%6);
            reference.end();
            if (expected.length != next[0]) throw new AssertionError("incomplete reference");
            next[0] = 0;
            optimized.begin();
            groups[phase].sample("working",t).draw(optimized,i%6,i/36,(i/6)%6);
            optimized.end();
            if (expected.length != next[0]) throw new AssertionError("incomplete submission");
        }
        System.out.println("576 machines, " + 576L*vertices + " vertices matched in order");
    }

    public static void main(String[] args) throws Exception {
        int count = 0;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(Paths.get(args[0]),"*.obj")) {
            for (Path file : files) {
                String name = file.getFileName().toString().replace(".obj","");
                Path data = file.resolveSibling(name + ".anim.json");
                if (!Files.isRegularFile(data)) continue;
                Mesh mesh = mesh(file);
                Model model = new Model(mesh,new String(Files.readAllBytes(data),StandardCharsets.UTF_8));
                Pose pose = model.pose();
                for (String clip : model.animations()) {
                    int[] seen = {0};
                    for (int i = 0; i < 120; i++) {
                        pose.sample(clip,i * model.clip(clip).length()/120);
                        pose.draw((part,v,x,y,z) -> seen[0] += v.length / 5,0,0,0);
                    }
                    if (seen[0] != mesh.vertices()*120) throw new AssertionError(clip);
                }
                for (String path : model.morphTargets().values()) {
                    Mesh to = mesh(file.resolveSibling(Paths.get(path).getFileName()));
                    model.pose(to).sample(model.animations().iterator().next(),0,0.5);
                }
                if (name.equals("MegaCrusher") && model.animations().contains("working"))
                    tower(model,mesh.vertices());
                count++;
                System.out.println(name + " " + mesh.vertices() + " vertices " + model.animations().size() + " clips");
            }
        }
        if (count == 0) throw new AssertionError("no paired models");
        System.out.println(count + " model bundles exercised");
    }
}
