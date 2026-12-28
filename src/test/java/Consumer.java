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
        Instances groups = new Instances(model,8);
        groups.begin();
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
            groups.draw(optimized,"working",t,i%6,i/36,(i/6)%6);
            optimized.end();
            if (expected.length != next[0]) throw new AssertionError("incomplete submission");
        }
        if (groups.sampled()!=8 || groups.drawn()!=576) throw new AssertionError("phase count");
        System.out.println("576 machines, " + 576L*vertices + " vertices matched in order");
    }

    public static void main(String[] args) throws Exception {
        int count = 0;
        Path root=Paths.get(args[0]);
        Assets pack=new Assets(path -> Files.newInputStream(root.resolve(Paths.get(path).getFileName())));
        try (DirectoryStream<Path> files = Files.newDirectoryStream(Paths.get(args[0]),"*.obj")) {
            for (Path file : files) {
                String name = file.getFileName().toString().replace(".obj","");
                Path data = file.resolveSibling(name + ".anim.json");
                if (!Files.isRegularFile(data)) continue;
                Mesh mesh = mesh(file);
                Model model = pack.animated("/"+file.getFileName());
                if (model.vertices()!=mesh.vertices()) throw new AssertionError(name);
                Pose pose = model.pose();
                for (String clip : model.animations()) {
                    int[] seen = {0};
                    for (int i = 0; i < 120; i++) {
                        pose.sample(clip,i * model.clip(clip).length()/120);
                        pose.draw((part,v,x,y,z) -> seen[0] += v.length / 5,0,0,0);
                    }
                    if (seen[0] != mesh.vertices()*120) throw new AssertionError(clip);
                }
                for (String target : model.morphTargets().keySet())
                    model.morph(target).sample(model.animations().iterator().next(),0,0.5);
                if (name.equals("MegaCrusher") && model.animations().contains("working"))
                    tower(model,mesh.vertices());
                count++;
                System.out.println(name + " " + mesh.vertices() + " vertices " + model.animations().size() + " clips");
            }
        }
        if (count == 0) throw new AssertionError("no paired models");
        System.out.println(count + " model bundles exercised");
        if (Files.exists(root.resolve("GraphPowered.anim.json"))) {
            Model graph = pack.load("/Motor.obj","/GraphPowered.anim.json");
            Pose p = graph.pose();
            for (int i=0;i<=100;i++) p.mix().between("slow","fast",.25,i/100.0).apply();
            if (p.revision()<50) throw new AssertionError("graph did not move");
            Model circle = pack.load("/Conveyor.obj","/SpellCircle.anim.json");
            Pose rune = circle.pose();
            long start = rune.revision();
            rune.sample("channel",1);
            if (rune.revision()==start) throw new AssertionError("missing UV motion");
            pack.load("/ChunkBakedShowcase.obj").pose().draw((name,v,x,y,z) -> {
                if (v.length==0) throw new AssertionError("static mesh");
            },0,0,0);
            Pose arm=pack.animated("/Turret.obj").pose();
            arm.mix().reach("turret_tip","turret_base",.875,.75,.5,32,1e-5).apply();
            double[] tip=new double[3];
            arm.locate("turret_tip",tip);
            if (Math.abs(tip[0]-.875)+Math.abs(tip[1]-.75)+Math.abs(tip[2]-.5)>.001)
                throw new AssertionError(java.util.Arrays.toString(tip));
            System.out.println("Shared Motor and Conveyor meshes, static showcase and turret reach passed");
        }
    }
}
