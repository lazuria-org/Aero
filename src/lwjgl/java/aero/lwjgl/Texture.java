package aero.lwjgl;

import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.ByteBuffer;
import javax.imageio.ImageIO;
import static org.lwjgl.opengl.GL11.*;

/** Load a standalone image once. A mod using the game's texture manager can pass its id directly. */
public final class Texture implements AutoCloseable {
    public enum Origin { TOP_LEFT, BOTTOM_LEFT }
    private int id;
    private final Thread owner = Thread.currentThread();

    private Texture(int id) { this.id = id; }

    /** The caller closes the input and the returned texture. Use a current context at resource load. */
    public static Texture load(InputStream input, Origin origin) throws IOException {
        java.util.Objects.requireNonNull(origin);
        BufferedImage image = ImageIO.read(input);
        if (image == null) throw new IOException("unsupported image");
        int w = image.getWidth(), h = image.getHeight();
        int limit = glGetInteger(GL_MAX_TEXTURE_SIZE);
        if (w>limit || h>limit || (long)w*h > 16777216L) throw new IOException("texture too large");
        ByteBuffer bytes = ByteBuffer.allocateDirect(w*h*4);
        for (int y=0; y<h; y++) for (int x=0; x<w; x++) {
            int pixel = image.getRGB(x,origin == Origin.TOP_LEFT ? y : h-1-y);
            bytes.put((byte)(pixel>>>16)).put((byte)(pixel>>>8)).put((byte)pixel).put((byte)(pixel>>>24));
        }
        bytes.flip();
        int saved = glGetInteger(GL_TEXTURE_BINDING_2D);
        int id = glGenTextures();
        if (id == 0) throw new IOException("texture creation failed");
        glPushClientAttrib(GL_CLIENT_PIXEL_STORE_BIT);
        try {
            glBindTexture(GL_TEXTURE_2D,id);
            glPixelStorei(GL_UNPACK_ALIGNMENT,1);
            glPixelStorei(GL_UNPACK_ROW_LENGTH,0);
            glPixelStorei(GL_UNPACK_SKIP_ROWS,0);
            glPixelStorei(GL_UNPACK_SKIP_PIXELS,0);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_REPEAT);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_REPEAT);
            glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,w,h,0,GL_RGBA,GL_UNSIGNED_BYTE,bytes);
            return new Texture(id);
        } catch (RuntimeException | Error failed) {
            glDeleteTextures(id);
            throw failed;
        } finally {
            glPopClientAttrib();
            glBindTexture(GL_TEXTURE_2D,saved);
        }
    }

    public int id() {
        if (Thread.currentThread()!=owner || id==0) throw new IllegalStateException("unavailable texture");
        return id;
    }

    @Override public void close() {
        if (id!=0) glDeleteTextures(id());
        id=0;
    }
}
