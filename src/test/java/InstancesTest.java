import aero.*;
import java.io.*;
import java.util.*;

public final class InstancesTest {
    static void check(boolean condition) { if (!condition) throw new AssertionError(); }
    public static void main(String[] args) throws Exception {
        String tri="v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3\n";
        Model model = new Model(Mesh.obj(new StringReader(tri)),
            "{\"animations\":{\"run\":{\"length\":1,\"loop\":true,\"bones\":{\"root\":{\"position\":"+
            "{\"0\":[0,0,0],\"1\":[16,0,0]}}}}}}");
        Model far = new Model(Mesh.obj(new StringReader(tri)));
        List<Pose> seen = new ArrayList<>();
        Instances.Target target = (p,x,y,z) -> seen.add(p);
        Instances row = new Instances(model,2);
        row.begin();
        for (int i=0; i<576; i++) row.draw(target,"run",i*.5,i,0,0);
        check(row.sampled()==2 && row.drawn()==576);
        check(seen.get(0)==seen.get(574) && seen.get(1)==seen.get(575));
        check(seen.get(0)!=seen.get(1));
        row.draw(target,"run",.50000000001,0,0,0);
        check(row.sampled()==3);
        row.draw(target,"run",.5,0,0,0);
        check(row.sampled()==3);
        row.begin();
        check(row.drawn()==0 && row.sampled()==0);
        Instances range = new Instances(model,2).distance(4,8,far);
        range.begin();
        range.draw(target,"run",0,0,0,3.99);
        range.draw(target,"run",0,0,0,4);
        range.draw(target,"run",0,0,0,8);
        range.draw(target,"run",0,0,0,8.01);
        check(range.drawn()==3 && range.sampled()==1 && range.culled()==1);
        check(seen.get(seen.size()-3).model()==model && seen.get(seen.size()-2).model()==far);
        range.begin((x,y,z) -> y>=0);
        range.draw(target,"run",.7,0,-1,0);
        check(range.drawn()==0 && range.sampled()==0 && range.culled()==1);
        Pose p = model.pose();
        long r = p.revision();
        check(p.sample("run",0).revision()==r);
        check(p.sample("run",.5).revision()!=r);
        p.draw((part,vertices,x,y,z) -> check(vertices[0]==.5f),0,0,0);
        check(model.bounds().width()==1 && model.bounds().centerY()==.5);
        System.out.println("Exact phases, reuse, eviction, detail, visibility, bounds and revision passed");
    }
}
