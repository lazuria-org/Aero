package aero.lwjgl;

import aero.*;
import java.nio.FloatBuffer;
import org.lwjgl.opengl.GL13;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL15.*;

/**
 * One compatibility context on the render thread. Upload once per changed pose.
 * Close before destroying the context. Use a try/finally pair around each pass.
 */
public final class Renderer implements Instances.Target, AutoCloseable {
    private static boolean prepared;
    private static final int WARM_DRAWS = 1024;
    private static final class Page {
        int id;
        Pose pose;
        long revision, age;
    }

    private final Page[] pages;
    private final Batch staging = new Batch(4096,this::upload);
    private final Thread owner = Thread.currentThread();
    private long clock, offset, poseBytes;
    private int bound, uploads, draws;
    private boolean closed, active;
    private Material current;

    public Renderer(int capacity) {
        if (capacity<1 || capacity>4096) throw new IllegalArgumentException("resident poses");
        pages = new Page[capacity];
        for (int i=0; i<capacity; i++) pages[i] = new Page();
        if ("1.8".equals(System.getProperty("java.specification.version"))) {
            synchronized (Renderer.class) {
                if (!prepared) {
                    prepare();
                    prepared = true;
                }
            }
        }
    }

    // HotSpot 8 may install several LWJGL native wrappers synchronously on the
    // drawing thread. Exercise the same state changes during resource loading.
    // A zero vertex draw leaves both color and depth untouched.
    private void prepare() {
        Material plain = new Material(0);
        FloatBuffer data = org.lwjgl.BufferUtils.createFloatBuffer(8);
        int buffer = glGenBuffers();
        if (buffer == 0) throw new IllegalStateException("buffer creation failed");
        try {
            for (int i=0; i<WARM_DRAWS; i++) {
                begin(plain);
                try {
                    glBindBuffer(GL_ARRAY_BUFFER,buffer);
                    glBufferData(GL_ARRAY_BUFFER,32L,GL_STREAM_DRAW);
                    glBufferSubData(GL_ARRAY_BUFFER,0L,data);
                    glInterleavedArrays(GL_T2F_N3F_V3F,0,0L);
                    glPushMatrix();
                    try {
                        glTranslated(0,0,0);
                        glRotated(0,0,1,0);
                        glScaled(1,1,1);
                        glDrawArrays(GL_TRIANGLES,0,0);
                    } finally { glPopMatrix(); }
                } finally { end(); }
            }
        } finally { glDeleteBuffers(buffer); }
    }

    public int uploads() { return uploads; }
    public int draws() { return draws; }

    public void begin(Material material) {
        checkThread();
        if (active || closed) throw new IllegalStateException("renderer unavailable");
        java.util.Objects.requireNonNull(material);
        glPushAttrib(GL_ALL_ATTRIB_BITS);
        glPushClientAttrib(GL_CLIENT_VERTEX_ARRAY_BIT);
        active = true;
        uploads = draws = bound = 0;
        try {
            glMatrixMode(GL_MODELVIEW);
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            GL13.glClientActiveTexture(GL13.GL_TEXTURE0);
            glEnable(GL_NORMALIZE);
            glEnable(GL_DEPTH_TEST);
            glEnable(GL_COLOR_MATERIAL);
            glColorMaterial(GL_FRONT_AND_BACK,GL_AMBIENT_AND_DIFFUSE);
            material(material);
        } catch (RuntimeException | Error failure) {
            end();
            throw failure;
        }
    }

    public void material(Material material) {
        requirePass();
        current = java.util.Objects.requireNonNull(material);
        toggle(GL_TEXTURE_2D,material.texture != 0);
        glBindTexture(GL_TEXTURE_2D,material.texture);
        glTexEnvi(GL_TEXTURE_ENV,GL_TEXTURE_ENV_MODE,GL_MODULATE);
        toggle(GL_LIGHTING,material.lit);
        toggle(GL_CULL_FACE,material.cull);
        glFrontFace(GL_CCW);
        glCullFace(GL_BACK);
        boolean additive = material.blend == Material.Blend.ADDITIVE;
        boolean transparent = additive || material.blend == Material.Blend.TRANSLUCENT;
        toggle(GL_ALPHA_TEST,material.blend == Material.Blend.CUTOUT);
        glAlphaFunc(GL_GREATER,.1f);
        toggle(GL_BLEND,transparent);
        glBlendFunc(GL_SRC_ALPHA,additive ? GL_ONE : GL_ONE_MINUS_SRC_ALPHA);
        glDepthMask(!transparent);
        brightness(1);
    }

    public void brightness(float value) {
        requirePass();
        if (!(value>=0 && value<=1)) throw new IllegalArgumentException("brightness");
        glColor4f(current.r*value,current.g*value,current.b*value,current.a);
    }

    private static void toggle(int state, boolean on) {
        if (on) glEnable(state);
        else glDisable(state);
    }

    @Override public void draw(Pose pose, double x, double y, double z) {
        draw(pose,x,y,z,0,1);
    }

    /** Rotate about the local origin before placing it. Angles in degrees. */
    public void draw(Pose pose, double x, double y, double z, double yaw, double scale) {
        requirePass();
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                || !Double.isFinite(yaw) || !(scale>0 && Double.isFinite(scale)))
            throw new IllegalArgumentException("transform");
        bind(pose);
        glPushMatrix();
        try {
            glTranslated(x,y,z);
            if (yaw != 0) glRotated(yaw,0,1,0);
            if (scale != 1) glScaled(scale,scale,scale);
            glDrawArrays(GL_TRIANGLES,0,pose.model().vertices());
            draws++;
        } finally { glPopMatrix(); }
    }

    /** Fit the bind-pose bounding sphere inside a unit inventory slot at the origin. */
    public void icon(Pose pose) {
        requirePass();
        Bounds b = pose.model().bounds();
        double size = b.diameter();
        glPushMatrix();
        try {
            glRotated(25,1,0,0);
            glRotated(-45,0,1,0);
            if (size > 0) glScaled(1/size,1/size,1/size);
            draw(pose,-b.centerX(),-b.centerY(),-b.centerZ());
        } finally { glPopMatrix(); }
    }

    private void bind(Pose pose) {
        long revision = pose.revision();
        Page page = pages[0];
        for (Page p : pages) {
            if (p.pose == pose) { page = p; break; }
            if (p.age < page.age) page = p;
        }
        page.age = ++clock;
        if (page.id == 0) {
            page.id = glGenBuffers();
            if (page.id == 0) throw new IllegalStateException("buffer creation failed");
        }
        boolean changed = bound != page.id;
        if (changed) glBindBuffer(GL_ARRAY_BUFFER,page.id);
        if (page.pose != pose || page.revision != revision) {
            page.pose = null;
            offset = 0;
            poseBytes = 32L*pose.model().vertices();
            staging.begin();
            try {
                pose.draw(staging,0,0,0);
                staging.end();
            } finally { staging.cancel(); }
            if (offset != poseBytes) throw new IllegalStateException("incomplete upload");
            page.pose = pose;
            page.revision = revision;
            uploads++;
        }
        if (changed) {
            glInterleavedArrays(GL_T2F_N3F_V3F,0,0L);
            bound = page.id;
        }
    }

    private void upload(FloatBuffer data, int vertices) {
        long bytes = 32L*vertices;
        // A complete pose only needs one call. Larger poses share one store across batches.
        if (offset == 0 && bytes == poseBytes) {
            glBufferData(GL_ARRAY_BUFFER,data,GL_STREAM_DRAW);
        } else {
            if (offset == 0) glBufferData(GL_ARRAY_BUFFER,poseBytes,GL_STREAM_DRAW);
            glBufferSubData(GL_ARRAY_BUFFER,offset,data);
        }
        offset += bytes;
    }

    public void end() {
        requirePass();
        glPopClientAttrib();
        glPopAttrib();
        current = null;
        active = false;
    }

    private void checkThread() {
        if (Thread.currentThread() != owner) throw new IllegalStateException("wrong render thread");
    }

    private void requirePass() {
        checkThread();
        if (!active) throw new IllegalStateException("begin a render pass");
    }

    /** Evict all model references and free device storage when packs change. */
    public void clear() {
        checkThread();
        if (active) throw new IllegalStateException("finish the pass first");
        for (Page page : pages) {
            if (page.id != 0) glDeleteBuffers(page.id);
            page.id = 0;
            page.pose = null;
            page.age = 0;
        }
    }

    @Override public void close() {
        if (active) end();
        clear();
        closed = true;
    }
}
