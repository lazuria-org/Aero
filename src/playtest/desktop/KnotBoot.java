import java.nio.file.*;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.impl.launch.knot.Knot;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;

public final class KnotBoot {
    public static void main(String[] args) throws Exception {
        Path dir = Paths.get("").toRealPath();
        if (!Files.isRegularFile(dir.resolve(".aero-test"))) throw new IllegalStateException();
        if (args[0].equals("lazuria"))
            Class.forName("lazuria.launch.Launch").getMethod("prepare",Path.class,boolean.class)
                .invoke(null,dir,false);
        ClassLoader loader = new Knot(EnvType.CLIENT).init(new String[]{"--gameDir",dir.toString()});
        Thread.currentThread().setContextClassLoader(loader);
        for (int i=1; i<args.length; i++) FabricLauncherBase.getLauncher().addToClassPath(Paths.get(args[i]));
        loader.loadClass("AeroClient").getMethod("play").invoke(null);
    }
}
