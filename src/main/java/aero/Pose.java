package aero;

/** Thread-confined model state. Reuse the transformed vertices for identical poses. */
public final class Pose {
    /** Packed triangles with x,y,z,u,v. Read only during this call. */
    public interface Sink {
        void draw(String part, float[] triangles, double x, double y, double z);
    }

    final Model model;
    final double[][] matrix;
    final float[][] output;
    private final float[][] morph;
    private final Mixer mixer;
    private final double[][] previousValues;
    private final boolean[] changed;
    private long revision;
    private Clip last;
    private double previous = Double.NaN;
    private double weight;

    Pose(Model model, Mesh target) {
        this.model = model;
        int count = model.names.length;
        if (target != null) model.checkTarget(target);
        mixer = new Mixer(this);
        previousValues = new double[count][15];
        changed = new boolean[count];
        matrix = new double[count][12];
        output = new float[count][];
        morph = target == null ? null : new float[count][];
        for (int i = 0; i < count; i++) {
            float[] points = model.vertices[i];
            if (points == null) continue;
            output[i] = new float[points.length];
            if (target != null) morph[i] = target.parts.get(model.names[i]);
        }
        rest();
    }

    public Model model() { return model; }
    /** Changes when drawable geometry may have changed. Valid for this pose only. */
    public long revision() { requireValid(); return revision; }
    public Animator animator() { return new Animator(this); }
    /** Start a fresh composition in this pose's reusable workspace. */
    public Mixer mix() { return mixer.reset(); }

    /** Write a transformed pivot in block units, relative to this model's origin. */
    public void locate(String bone, double[] xyz) {
        requireValid();
        int i = model.index(bone);
        locate(matrix[i],model.pivots[i],xyz);
    }

    static void locate(double[] m, double[] p, double[] out) {
        for (int i=0; i<12; i+=4) out[i/4] = m[i]*p[0]+m[i+1]*p[1]+m[i+2]*p[2]+m[i+3];
    }

    private void requireValid() {
        if (!Double.isFinite(previous)) throw new IllegalStateException("invalid pose");
    }

    public Pose rest() { return apply(null,0,0); }
    public Pose sample(String animation, double seconds) { return sample(animation,seconds,0); }
    public Pose sample(String animation, double seconds, double blend) {
        Clip clip = model.clip(animation);
        return apply(clip,clip.local(seconds),blend);
    }

    public void draw(Sink sink, double x, double y, double z) {
        requireValid();
        for (int i : model.drawOrder) sink.draw(model.names[i],output[i],x,y,z);
    }

    public void drawPart(String name, Sink sink, double x, double y, double z) {
        requireValid();
        int i = model.index(name);
        if (output[i] == null) throw new IllegalArgumentException("no geometry for " + name);
        sink.draw(name,output[i],x,y,z);
    }

    private Pose apply(Clip clip, double time, double blend) {
        if (clip == last && time == previous && blend == weight) return this;
        mixer.base(clip,time);
        commit(blend);
        previous = time;
        last = clip;
        return this;
    }

    void commit(double blend) {
        if (!(blend >= 0 && blend <= 1) || (blend != 0 && morph == null))
            throw new IllegalArgumentException("missing morph or invalid weight");
        boolean all = !Double.isFinite(previous);
        previous = Double.NaN;
        boolean updated = false;
        for (int i = 0; i < matrix.length; i++) {
            double[] values = mixer.values[i];
            int parent = model.parents[i];
            changed[i] = all || (parent >= 0 && changed[parent]) ||
                !java.util.Arrays.equals(values,previousValues[i]);
            if (changed[i]) {
                calculate(model,matrix,values,i);
                System.arraycopy(values,0,previousValues[i],0,15);
            }
            if (output[i] != null && (changed[i] || blend != weight)) {
                transform(i,blend,values);
                updated = true;
            }
        }
        if (updated) revision++;
        previous = -1;
        last = null;
        weight = blend;
    }

    static void calculate(Model model, double[][] matrices, double[] values, int i) {
        local(matrices[i],model.pivots[i],values);
        if (model.parents[i] >= 0) compose(matrices[model.parents[i]],matrices[i]);
        for (double d : matrices[i]) if (!Double.isFinite(d)) throw new IllegalArgumentException("invalid transform");
    }

    private void transform(int bone, double blend, double[] values) {
        double[] m = matrix[bone];
        float[] from = model.vertices[bone], to = morph == null ? null : morph[bone], out = output[bone];
        for (int i = 0; i < from.length; i += Mesh.STRIDE) {
            double x = from[i], y = from[i+1], z = from[i+2];
            if (blend != 0) {
                x += blend*(to[i]-x);
                y += blend*(to[i+1]-y);
                z += blend*(to[i+2]-z);
            }
            out[i] = finite(m[0]*x+m[1]*y+m[2]*z+m[3]);
            out[i+1] = finite(m[4]*x+m[5]*y+m[6]*z+m[7]);
            out[i+2] = finite(m[8]*x+m[9]*y+m[10]*z+m[11]);
            out[i+3] = finite(from[i+3]*values[12]+values[9]);
            out[i+4] = finite(from[i+4]*values[13]+values[10]);
        }
    }

    private static float finite(double x) {
        float v = (float)x;
        if (!Float.isFinite(v)) throw new IllegalArgumentException("non-finite pose");
        return v;
    }

    /** Row-major affine matrix. Scale about the pivot, then rotate X, Y, Z. */
    private static void local(double[] m, double[] pivot, double[] v) {
        double x = Math.toRadians(v[3]), y = Math.toRadians(v[4]), z = Math.toRadians(v[5]);
        double a = Math.cos(x), b = Math.sin(x), c = Math.cos(y), d = Math.sin(y);
        double e = Math.cos(z), f = Math.sin(z);
        m[0] = e*c*v[6]; m[1] = (e*d*b-f*a)*v[7]; m[2] = (e*d*a+f*b)*v[8];
        m[4] = f*c*v[6]; m[5] = (f*d*b+e*a)*v[7]; m[6] = (f*d*a-e*b)*v[8];
        m[8] = -d*v[6];  m[9] = c*b*v[7];          m[10] = c*a*v[8];
        for (int row = 0; row < 3; row++) {
            int i = row*4;
            m[i+3] = pivot[row] + v[row]/16 - m[i]*pivot[0] - m[i+1]*pivot[1] - m[i+2]*pivot[2];
        }
    }

    private static void compose(double[] parent, double[] m) {
        for (int j = 0; j < 4; j++) {
            double x = m[j], y = m[j+4], z = m[j+8];
            for (int i = 0; i < 12; i += 4)
                m[i+j] = parent[i]*x + parent[i+1]*y + parent[i+2]*z + (j == 3 ? parent[i+3] : 0);
        }
    }
}
