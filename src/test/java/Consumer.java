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
                count++;
                System.out.println(name + " " + mesh.vertices() + " vertices " + model.animations().size() + " clips");
            }
        }
        if (count == 0) throw new AssertionError("no paired models");
        System.out.println(count + " model bundles exercised");
    }
}
