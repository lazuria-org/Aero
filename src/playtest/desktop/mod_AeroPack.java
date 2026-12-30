import aero.Batch;
import aero.Mesh;
import aero.Model;
import aero.Pose;
import java.io.IOException;
import java.io.StringReader;

/** A disposable ModLoader consumer for pack and headless hosted-world rehearsals. */
public final class mod_AeroPack extends BaseMod {
    public String Version() { return "1"; }

    public mod_AeroPack() {
        String obj="o slider\nv 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3\n";
        String clip="{\"animations\":{\"lift\":{\"length\":2,\"bones\":{\"slider\":{"+
                "\"position\":{\"0\":[0,0,0],\"2\":[0,16,0]}}}}}}";
        try {
            Pose pose=new Model(Mesh.obj(new StringReader(obj)),clip).pose();
            int[] seen={0};
            Batch batch=new Batch(7,(data,n) -> {
                for(int i=0;i<n;i+=3) {
                    float y=seen[0]++/32f;
                    if (data.get(i*8+6)!=y || data.get(i*8+14)!=y || data.get(i*8+22)!=y+1)
                        throw new AssertionError("Wrong slider pose");
                }
            });
            batch.begin();
            for(int i=0;i<32;i++) pose.sample("lift",i/16.0).draw(batch,0,0,0);
            batch.end();
            if (seen[0]!=32 || batch.draws()!=5) throw new AssertionError("Missing Aero samples");
            System.out.println("AERO_PACK poses=32 draws=5");
        } catch (IOException failed) { throw new IllegalStateException(failed); }
    }
}
