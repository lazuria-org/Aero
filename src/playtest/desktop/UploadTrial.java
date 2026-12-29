import aero.*;
import aero.lwjgl.*;
import java.io.StringReader;
import java.nio.FloatBuffer;
import java.util.Arrays;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.*;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL15.*;

/** Private LWJGL test. The expected stream comes directly from the pose. */
public final class UploadTrial {
    private static final String HEAD="o part\nv 0 0 0\nv 1 0 0\nv 0 1 0\n"+
            "vt 0 0\nvt 1 0\nvt 0 1\n";
    private static final String CLIP="{\"animations\":{\"move\":{\"length\":2,\"loop\":\"loop\","+
            "\"bones\":{\"part\":{\"position\":{\"0\":[0,0,0],\"2\":[16,0,0]}}}}}}";
    private static final Material PLAIN=new Material(0);
    private static final int[] SIZES={1,4095,4096,4097,8193};

    private static Model model(int triangles) throws Exception {
        StringBuilder obj=new StringBuilder(HEAD);
        for (int i=0;i<triangles;i++) obj.append(i%2==0?"f 1/1 2/2 3/3\n":"f 3/3 2/2 1/1\n");
        return new Model(Mesh.obj(new StringReader(obj.toString())),CLIP);
    }

    private static void check(boolean ok,String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static void verify(Renderer renderer,Pose pose,int triangles) {
        int count=triangles*3*8;
        check(glGetBufferParameteri(GL_ARRAY_BUFFER,GL_BUFFER_SIZE)==count*4,"size");
        FloatBuffer got=BufferUtils.createFloatBuffer(count);
        glGetBufferSubData(GL_ARRAY_BUFFER,0L,got);
        pose.draw((name,data,x,y,z) -> {
            for(int i=0;i<data.length;i+=15) {
                // Alternating planar faces have a unit normal along Z.
                float sign=Math.signum((data[i+5]-data[i])*(data[i+11]-data[i+1])-
                        (data[i+6]-data[i+1])*(data[i+10]-data[i]));
                for (int k=i;k<i+15;k+=5) {
                    check(got.get()==data[k+3] && got.get()==data[k+4],"UV");
                    check(got.get()==0 && got.get()==0 && got.get()==sign,"normal");
                    for(int j=0;j<3;j++) check(got.get()==data[k+j],"position");
                }
            }
        },0,0,0);
        check(!got.hasRemaining() && glGetError()==GL_NO_ERROR,"incomplete upload");
        check(renderer.uploads()==1,"wrong upload count");
    }

    private static void exercise() throws Exception {
        int previous=glGenBuffers();
        glBindBuffer(GL_ARRAY_BUFFER,previous);
        try (Renderer renderer=new Renderer(1)) {
            for (int n:SIZES) {
                Pose pose=model(n).pose();
                for (int f=0;f<3;f++) {
                    pose.sample("move",f*.5);
                    renderer.begin(PLAIN);
                    try {
                        renderer.draw(pose,0,0,0);
                        renderer.draw(pose,1,2,3);
                        verify(renderer,pose,n);
                        check(renderer.draws()==2,"resident draw");
                    } finally {renderer.end();}
                    check(glGetInteger(GL_ARRAY_BUFFER_BINDING)==previous,"binding");
                }
            }
        } finally {glDeleteBuffers(previous);}
        System.out.println("UPLOAD verified="+Arrays.toString(SIZES)+" poses=15");
    }

    public static void main(String[] args) throws Exception {
        Pbuffer context=new Pbuffer(32,32,new PixelFormat(),null);
        try {
            context.makeCurrent();
            System.out.println(glGetString(GL_RENDERER));
            exercise();
        } finally { context.destroy(); }
    }
}
