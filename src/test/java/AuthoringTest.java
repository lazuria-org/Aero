import aero.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class AuthoringTest {
    private static final String TRI="o box\nv 1 0 0\nv 0 0 0\nv 0 1 0\nf 1 2 3\n";
    private static final String BB=("{'elements':[{'uuid':'b','name':'box'}],"+
        "'groups':[{'uuid':'g','name':'hinge','origin':[0,0,0]}],"+
        "'outliner':[{'uuid':'g','children':['b']}],"+
        "'animations':[{'name':'turn','length':1,'loop':'once','animators':{'g':{'type':'bone',"+
        "'keyframes':[{'channel':'rotation','time':0,'interpolation':'linear',"+
        "'data_points':[{'x':'0','y':0,'z':'0'}]},{'channel':'rotation','time':1,"+
        "'data_points':[{'x':0,'y':0,'z':180}]}]}}}]}").replace('\'','"');
    private static Model load(String data) throws IOException {
        Assets assets = new Assets(path -> new ByteArrayInputStream((path.endsWith(".obj") ? TRI : data)
            .getBytes(StandardCharsets.UTF_8)));
        return assets.load("/shape.obj","/shape.bbmodel");
    }
    private static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    private static void reject(String data) throws IOException {
        try { load(data); throw new AssertionError(); } catch (IllegalArgumentException expected) {}
    }

    public static void main(String[] args) throws Exception {
        Model model = load(BB);
        byte[] oldNote=("#\u0097\n"+TRI).getBytes(StandardCharsets.ISO_8859_1);
        Assets archive=new Assets(path -> new ByteArrayInputStream(oldNote));
        check(archive.load("/old.obj").vertices()==3);
        oldNote[0]='o';
        try { archive.load("/broken.obj"); throw new AssertionError(); }
        catch (IllegalArgumentException expected) { check(expected.getMessage().contains("UTF-8")); }
        model.pose().sample("turn",.5).draw((part,v,x,y,z) -> {
            check(part.equals("box") && Math.abs(v[0])<.00001 && v[1]==1);
        },0,0,0);
        reject(BB.replace("linear","bezier"));
        reject(BB.replace("\"0\"","\"query.time\""));
        reject(BB.replace("\"children\":[\"b\"]","\"children\":[\"missing\"]"));
        reject(BB.replace("\"time\":1","\"time\":0"));
        String clips=("{'animations':{'left':{'length':1,'loop':true,'bones':{'box':{'position':{'0':[16,0,0]}}},"+
            "'keyframes':{'sound':{'0':{'name':'start'},'1':{'name':'end'}}}},"+
            "'right':{'length':1,'bones':{'box':{'position':{'0':[0,16,0]}}}}}}").replace('\'','"');
        Mesh mesh=Mesh.obj(new StringReader(TRI));
        Model m=new Model(mesh,clips);
        List<String> log=new ArrayList<>();
        Animator clock=m.pose().animator().play("left",0);
        for (int i=0;i<400;i++) clock.tick((time,kind,name,bone) -> log.add(name));
        check(clock.time()==20 && log.size()==41 && log.get(39).equals("end") && log.get(40).equals("start"));
        clock.restart().tick((t,k,n,l) -> log.add(n));
        check(clock.time()==.05 && log.size()==42 && log.get(41).equals("start"));
        clock.partial(.5f).apply().draw((part,v,x,y,z) -> check(v[0]==2),0,0,0);
        m.pose().mix().between("left","right",0,.25).apply().draw((part,v,x,y,z) ->
            check(v[0]==1.75 && v[1]==.25),0,0,0);
        for (String bad : new String[]{"\"lenth\"","\"interpolation\"","\"animatons\""}) {
            try {
                new Model(mesh,clips.replace(bad.contains("animat") ? "\"animations\"" : "\"length\"",bad));
                throw new AssertionError("silently accepted "+bad);
            } catch (IllegalArgumentException expected) {}
        }
        System.out.println("Blockbench, numeric keys, tick events, speed blend and strict schema passed");
    }
}
