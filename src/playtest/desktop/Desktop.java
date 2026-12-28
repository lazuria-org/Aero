import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Run the private consumer on a disposable copy of a world. Requires a desktop and JDK 21. */
final class Desktop {
    static Path input(String name) throws IOException {
        String s = System.getenv(name);
        if (s==null || s.isEmpty()) throw new IOException("Set "+name);
        return Path.of(s).toRealPath();
    }

    static void run(String mode) throws Exception {
        boolean boron=mode.endsWith("+boron");
        String loader=mode.split("\\+",-1)[0];
        if (!Set.of("classic","modloader","forge","station","lazuria").contains(loader)
                || !mode.equals(loader+(boron ? "+boron" : ""))) throw new IllegalArgumentException(mode);
        boolean station=loader.equals("station"), lazuria=loader.equals("lazuria");
        Path driver=input("AERO_DRIVER"), seed=input("AERO_STARTER"), client=input("WL_REFERENCE_JAR");
        Path libs=input(lazuria ? "LAZURIA_LIBS" : "BABRIC_LIBS"), natives=input("AERO_NATIVES");
        Path java=station ? Path.of(System.getProperty("java.home")) : input("GAME_JDK");
        Path base=Files.createDirectories(Path.of("build/playtest").toAbsolutePath());
        Path root=Files.createTempDirectory(base,mode+"-"), game=Files.createDirectory(root.resolve(".minecraft"));
        System.out.println(root);
        Path mods=Files.createDirectory(game.resolve("mods"));
        Files.createFile(game.resolve(".aero-test"));
        Files.writeString(game.resolve("options.txt"),"music:0.0\nsound:0.0\nviewDistance:3\nfpsLimit:0\n");
        if (!Files.isRegularFile(seed.resolve("level.dat"))) throw new IOException("Expected a starter world");
        Path target=Files.createDirectory(game.resolve("saves")).resolve("world");
        try (var paths=Files.walk(seed)) {
            for (Path path : paths.toList()) {
                if (Files.isSymbolicLink(path)) throw new IOException("Symlink in world");
                Files.copy(path,target.resolve(seed.relativize(path)));
            }
        }
        List<String> args=new ArrayList<>(List.of(java.resolve("bin/java").toString(),"-Xms384m","-Xmx1536m",
            "-XX:ActiveProcessorCount=3","-XX:+UseSerialGC","-Dfabric.gameVersion=b1.7.3",
            "-Djava.awt.headless=false","-Dhttp.proxyHost=127.0.0.1","-Dhttp.proxyPort=1",
            "-Dhttps.proxyHost=127.0.0.1","-Dhttps.proxyPort=1","-Duser.home="+root,
            "-Djava.library.path="+natives,"-Dorg.lwjgl.librarypath="+natives,
            "-Dmodels="+input("AERO_MODELS"),"-Dframes="+Integer.getInteger("frames",240),
            "-Ddirect="+Boolean.getBoolean("direct")));
        Path core=driver.resolve("aero.jar"), gl=driver.resolve("aero-lwjgl.jar");
        for (Path artifact : List.of(core,gl))
            if (Files.mismatch(artifact,Path.of("build").resolve(artifact.getFileName()))!=-1)
                throw new IOException("Driver and current build differ for "+artifact);
        if (boron) {
            Path file=input("BORON_DIST").resolve(station ? "boron-stationapi.jar" :
                    lazuria ? "boron-lazuria.jar" : "boron-classic.jar");
            if (station || lazuria) Files.copy(file,mods.resolve(file.getFileName()));
            else args.add("-javaagent:"+file+"=client");
        }
        if (station || lazuria) {
            Path file=input(station ? "STATION_API" : "LAZURIA_MOD");
            Files.copy(file,mods.resolve(file.getFileName()));
            if (station) {
                for (String pkg : List.of("java.base/java.lang","java.base/java.util","java.base/java.io",
                        "java.base/java.nio","java.desktop/sun.awt","java.desktop/sun.java2d"))
                    args.add("--add-opens="+pkg+"=ALL-UNNAMED");
                if (File.separatorChar=='\\') args.add("--add-opens=java.desktop/sun.awt.windows=ALL-UNNAMED");
            }
            args.addAll(List.of("-cp",driver.resolve("boot")+File.pathSeparator+libs+File.separator+"*"+
                    File.pathSeparator+client,"KnotBoot",loader,core.toString(),gl.toString(),
                    driver.resolve(station ? "station.jar" : "intermediary.jar").toString()));
        } else {
            var cp=new ArrayList<Path>();
            if (!loader.equals("classic")) {
                Files.copy(driver.resolve("entry.jar"),mods.resolve("entry.jar"));
                args.add("-Dforge="+loader.equals("forge"));
                Path classic=input("CLASSIC_LIBS");
                if (loader.equals("forge")) cp.addAll(List.of(classic.resolve("forge.jar"),classic.resolve("mp.jar")));
                cp.add(classic.resolve("ml.jar"));
            }
            cp.addAll(List.of(core,gl,driver.resolve("clientOfficial.jar"),libs.resolve("lwjgl.jar"),
                    libs.resolve("lwjgl_util-2.9.3.jar"),libs.resolve("jinput.jar"),client));
            args.addAll(List.of("-cp",String.join(File.pathSeparator,cp.stream().map(Path::toString).toList()),"AeroClient"));
        }
        Files.copy(driver.resolve("SHA256SUMS"),root.resolve("SHA256SUMS"));
        ProcessBuilder p=new ProcessBuilder(args).directory(game.toFile()).redirectOutput(root.resolve("stdout").toFile())
            .redirectError(root.resolve("stderr").toFile());
        for (String key : List.of("APPDATA","LOCALAPPDATA","HOME")) p.environment().put(key,root.toString());
        Process proc=p.start();
        if (!proc.waitFor(240,TimeUnit.SECONDS)) {
            proc.destroyForcibly().waitFor();
            throw new IOException("Timed out in "+root);
        }
        String output=new String(Files.readAllBytes(root.resolve("stdout")));
        output.lines().filter(s -> s.startsWith("PIXELS ") || s.startsWith("GPU ") || s.startsWith("PRESS ")
                || s.startsWith("MEASURE ") || s.startsWith("SETUP_NS ") || s.startsWith("SECOND_NS "))
                .forEach(System.out::println);
        if (proc.exitValue()!=0 || !output.contains("AERO_PASS") || !output.contains("PRESS visible="))
            throw new IOException("Client failed in "+root);
        if ((loader.equals("forge") && !output.contains("AERO_FORGE 1.0.6"))
                || (loader.equals("modloader") && !output.contains("AERO_MODLOADER"))
                || (station && !output.contains("Finished Station API setup"))
                || (lazuria && !Files.isRegularFile(game.resolve("lazuria-loader-report.tsv")))
                || (boron && !output.contains("BORON_READY")))
            throw new IOException("Missing platform evidence in "+root);
        System.out.println("PASS "+mode);
    }
    public static void main(String[] args) throws Exception {
        if (args.length==0) throw new IllegalArgumentException("Provide one or more platform names");
        for (String mode : args) run(mode);
    }
}
