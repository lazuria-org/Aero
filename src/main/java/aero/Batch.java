package aero;

import java.nio.*;

/**
 * Single-texture fixed-function triangle batch, in submission order.
 * Direct native storage is allocated once. The consumer draws synchronously.
 */
public final class Batch implements Pose.Sink, Instances.Target {
    public interface Target {
        /** GL_T2F_N3F_V3F, triangle list. Do not retain the borrowed buffer. */
        void triangles(FloatBuffer data, int vertices);
    }

    private final Target target;
    private final FloatBuffer buffer;
    private final FloatBuffer view;
    // Copy whole triangles to direct storage in groups, with at most 24 KiB of scratch.
    private final float[] packet;
    private int used;
    private boolean active;
    private int submitted, calls;

    public Batch(int triangles, Target target) {
        if (triangles < 1 || triangles > 1048576) throw new IllegalArgumentException("batch capacity");
        this.target = java.util.Objects.requireNonNull(target);
        buffer = ByteBuffer.allocateDirect(triangles * 3 * 8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        view = buffer.asReadOnlyBuffer();
        packet = new float[Math.min(triangles,256)*24];
    }

    public void begin() {
        if (active) throw new IllegalStateException("unfinished batch");
        submitted = calls = used = 0;
        buffer.clear();
        active = true;
    }

    public int vertices() { return submitted; }
    public int draws() { return calls; }

    @Override public void draw(Pose pose, double x, double y, double z) {
        pose.draw(this,x,y,z);
    }

    @Override public void draw(String part, float[] data, double x, double y, double z) {
        if (!active) throw new IllegalStateException("call begin");
        if (data.length % 15 != 0 || !Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z))
            throw new IllegalArgumentException("invalid triangle batch");
        for (int i = 0; i < data.length; i += 15) {
            if (used == packet.length || used == buffer.remaining()) {
                drain();
                if (!buffer.hasRemaining()) flush();
            }
            double ax = data[i+5]-(double)data[i], ay = data[i+6]-(double)data[i+1], az = data[i+7]-(double)data[i+2];
            double bx = data[i+10]-(double)data[i], by = data[i+11]-(double)data[i+1], bz = data[i+12]-(double)data[i+2];
            double dx = ay*bz-az*by, dy = az*bx-ax*bz, dz = ax*by-ay*bx;
            double norm = Math.sqrt(dx*dx + dy*dy + dz*dz);
            if (norm == 0) norm = 1;
            float nx = (float)(dx/norm), ny = (float)(dy/norm), nz = (float)(dz/norm);
            int at = used;
            vertex(at,    data,i,   nx,ny,nz,x,y,z);
            vertex(at+8,  data,i+5, nx,ny,nz,x,y,z);
            vertex(at+16, data,i+10,nx,ny,nz,x,y,z);
            used = at+24;
            submitted += 3;
        }
    }

    private void vertex(int at, float[] data, int k, float nx, float ny, float nz,
                        double x, double y, double z) {
        packet[at]=data[k+3]; packet[at+1]=data[k+4];
        packet[at+2]=nx; packet[at+3]=ny; packet[at+4]=nz;
        packet[at+5]=(float)(data[k]+x);
        packet[at+6]=(float)(data[k+1]+y);
        packet[at+7]=(float)(data[k+2]+z);
    }

    private void drain() {
        if (used == 0) return;
        buffer.put(packet,0,used);
        used = 0;
    }

    private void flush() {
        drain();
        if (buffer.position() == 0) return;
        view.clear();
        view.limit(buffer.position());
        try {
            target.triangles(view,buffer.position()/8);
            calls++;
        } catch (RuntimeException | Error failure) {
            active = false;
            throw failure;
        } finally {
            buffer.clear();
        }
    }

    public void end() {
        if (!active) throw new IllegalStateException("no batch");
        active = false;
        flush();
    }

    public void cancel() {
        used = 0;
        buffer.clear();
        active = false;
    }
}
