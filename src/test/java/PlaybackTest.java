import aero.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class PlaybackTest {
    private static final String MESH = "o tip\nv 2 0 0\nv 2 1 0\nv 1 0 0\nf 1 2 3\n";
    private static final String JSON = ("{'format_version':'1.1','pivots':{'arm':[16,0,0],'tip':[32,0,0]}," +
        "'childMap':{'arm':'base','tip':'arm'},'morph_targets':{'big':'/big.obj'}," +
        "'animations':{'lift':{'length':1,'loop':'loop','bones':{'base':{'position':{'0':[0,0,0],'1':[0,16,0]}}}," +
        "'keyframes':{'sound':{'0':{'name':'go'},'0.5':{'name':'hit','locator':'tip'}}}}," +
        "'lock':{'length':1,'loop':'hold_on_last_frame','bones':{'base':{'position':{'0':[0,32,0]}}}}," +
        "'once':{'length':1,'loop':'play_once','bones':{'arm':{'rotation':{'0':[0,0,90]}}}}," +
        "'spin':{'length':1,'bones':{'arm':{'rotation':{'0':[0,0,0],'1':[0,0,360]}}}}," +
        "'turn':{'length':1,'bones':{'arm':{'rotation':{'0':[0,0,0],'1':[90,90,0]}}}}}}").replace('\'','"');

    private static void check(boolean condition) { if (!condition) throw new AssertionError(); }
    private static void near(double actual, double expected) {
        if (!(Math.abs(actual - expected) < 1e-5)) throw new AssertionError(actual + " != " + expected);
    }
    private static void point(Pose pose, double x, double y, double z) {
        double[] p = new double[3];
        pose.locate("tip",p);
        near(p[0],x); near(p[1],y); near(p[2],z);
    }
    private static void reject(Runnable call) {
        try { call.run(); } catch (IllegalArgumentException good) { return; }
        throw new AssertionError("accepted invalid input");
    }
    public static void main(String[] args) throws Exception {
        int[] reads = {0};
        Assets pack = new Assets(path -> {
            reads[0]++;
            String content = path.equals("/lift.obj") ? MESH : path.equals("/lift.anim.json") ? JSON :
                path.equals("/big.obj") ? MESH.replace("v 2 0","v 4 0") : null;
            return content == null ? null : new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8));
        });
        Model m = pack.animated("/lift.obj");
        check(m == pack.animated("/lift.obj") && reads[0] == 3);
        check(m.bones().containsAll(Arrays.asList("base","arm","tip")));
        check(m.vertices()==3);
        pack.clear();
        check(m != pack.animated("/lift.obj") && reads[0]==6);
        try { pack.load("/bad/../lift.obj"); throw new AssertionError(); }
        catch (IllegalArgumentException expected) { check(reads[0]==6); }
        try { pack.load("/absent.obj"); throw new AssertionError(); }
        catch (FileNotFoundException expected) { check(expected.getMessage().contains("absent")); }
        m.morph("big").sample("lift",0,.5).draw((part,v,x,y,z) -> near(v[0],3),0,0,0);
        Pose pose = m.pose();
        point(pose.sample("spin",.5),0,0,0);
        // Half of a 120 degree rotation about (1,1,-1) in the parent's frame.
        point(pose.sample("turn",.5),1+2./3,-1./3,-2./3);
        point(pose.mix().layer("lift",.5,1).add("lock",0,.25).turn("arm",0,0,90).apply(),1,2,0);
        point(pose.mix().layer("lock",0,1).layer("lift",.5,.5).apply(),2,1.25,0);
        point(pose.mix().layer("lock",0,1).layer("lift",.5,1,"arm").apply(),2,2,0);
        point(pose.mix().move("base",0,16,0).reach("tip","base",1,2,0,16,.0001).apply(),1,2,0);
        point(pose.rest(),2,0,0);
        reject(() -> pose.mix().reach("base","tip",1,0,0,2,.1));
        reject(() -> pose.mix().turn("arm",0,0,Double.NaN));
        reject(() -> pose.mix().add("lock",0,1.1));
        reject(() -> pose.sample("lock",0,.1));
        point(pose.rest(),2,0,0);
        reject(() -> new Model(Geometry.block("{\"elements\":[]}")));
        Mesh mesh = Mesh.obj(new StringReader(MESH));
        reject(() -> new Model(mesh, JSON.replace("1.1","5.0")));
        reject(() -> new Model(mesh, JSON.replace("\"lift\"","\"\"")));
        reject(() -> new Model(mesh, JSON.replace("\"position\"","\"positions\"")));
        List<String> log = new ArrayList<>();
        Clip.Listener listener = (t,k,n,l) -> log.add(n+l);
        Animator a = m.pose().animator().play("lift",0);
        a.advance(.5,listener);
        point(a.frame(.25).apply(),2,.75,0);
        point(a.frame(0).apply(),2,.5,0);
        a.play("lift",.5).advance(0,listener);
        check(log.equals(Arrays.asList("go","hittip")));
        a.advance(1,listener);
        check(log.equals(Arrays.asList("go","hittip","go","hittip")));
        a.play("lock",1).advance(.5,listener);
        point(a.frame(0).apply(),2,1.25,0);
        a.play("lift",1);
        point(a.frame(0).apply(),2,1.25,0);
        a.advance(.5,listener);
        point(a.frame(0).apply(),2,.875,0);
        a.seek("lift",.5).advance(.5,listener);
        check(log.size()==7);
        check(a.animation().equals("lift") && a.time()==1);
        a.play("once",0).advance(.9,listener);
        point(a.frame(0).apply(),1,1,0);
        a.advance(.1,listener);
        check(a.finished());
        point(a.frame(0).apply(),2,0,0);
        a.play("lock",0).advance(2,listener);
        point(a.frame(0).apply(),2,2,0);
        reject(() -> a.play("missing",0));
        reject(() -> a.advance(-.1,listener));
        reject(() -> a.frame(Double.NaN));
        System.out.println("Resource lifetime, hierarchy, rotation, mixing, IK, events and replay passed");
    }
}
