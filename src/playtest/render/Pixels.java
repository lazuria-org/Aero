import aero.*;
import java.nio.*;
import static worldline.render.bridge.WorldlineGlBridge.*;

/** Independent rectangle coverage on the installed Worldline Mesa bridge. */
public final class Pixels {
    private static final int SIDE = 128, FLOAT = 0x1406, ARRAY = 0x8074, TRIANGLES = 4;
    private static final int COLOR = 0x4000, RGBA = 0x1908, BYTE = 0x1401;

    public static void main(String[] args) {
        loadLibrary(args[0]);
        long context = createContext(SIDE,SIDE);
        try {
            String cube = "{\"elements\":[{\"name\":\"panel\",\"from\":[0,0,0],\"to\":[8,8,0]," +
                    "\"faces\":{\"south\":{\"uv\":[0,0,16,16]}}}]}";
            String motion = "{\"animations\":{\"slide\":{\"length\":4,\"loop\":\"loop\",\"bones\":{" +
                    "\"panel\":{\"position\":{\"0\":[0,0,0],\"4\":[16,0,0]}}}}}}";
            Pose pose = new Model(Geometry.block(cube),motion).pose();
            glViewport(0,0,SIDE,SIDE);
            glClearColor(0,0,0,1);
            glColor4f(1,1,1,1);
            glEnableClientState(ARRAY);
            ByteBuffer bytes = ByteBuffer.allocateDirect(SIDE*SIDE*4);
            for (int capacity : new int[]{1,8}) {
                Batch batch = new Batch(capacity,(vertices,n) -> {
                    glVertexPointerBuf(3,FLOAT,32,vertices,20);
                    glDrawArrays(TRIANGLES,0,n);
                });
                for (int tick = 0; tick < 8; tick++) {
                    glClear(COLOR);
                    batch.begin();
                    pose.sample("slide",tick).draw(batch,-0.75,-0.25,0);
                    batch.end();
                    glReadPixels(0,0,SIDE,SIDE,RGBA,BYTE,bytes,0);
                    if (glGetError() != 0) throw new AssertionError("OpenGL error");
                    int x0 = 16 + (tick % 4)*16;
                    for (int y = 0; y<SIDE; y++) for (int x = 0; x<SIDE; x++) {
                        int expected = x>=x0 && x<x0+32 && y>=48 && y<80 ? 255 : 0;
                        int i = 4*(y*SIDE+x);
                        for (int c = 0; c < 3; c++)
                            if ((bytes.get(i+c)&255) != expected)
                                throw new AssertionError("tick " + tick + " at " + x + "," + y);
                    }
                }
            }
            glDisableClientState(ARRAY);
            System.out.println("16 frames matched exact 128x128 RGB coverage on " + glGetString(0x1f01));
        } finally {
            destroyContext(context);
        }
    }
}
