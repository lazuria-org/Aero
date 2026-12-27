package aero;

/** Thread-confined model state. Reuse the transformed vertices for identical poses. */
public final class Pose {
    /** Packed triangles with x,y,z,u,v. Read only during this call. */
    public interface Sink {
        void draw(String part, float[] triangles, double x, double y, double z);
    }

    private final Model model;
    private final double[][] matrix;
    private final float[][] output, morph;
    private final double[] values = new double[15];
    private Clip last;
    private double previous = Double.NaN;
    private double weight;

    Pose(Model model, Mesh target) {
        this.model = model;
        int count = model.names.length, meshes = 0;
        matrix = new double[count][12];
        output = new float[count][];
        morph = new float[count][];
        for (int i = 0; i < count; i++) {
            float[] points = model.vertices[i];
            if (points == null) continue;
            output[i] = new float[points.length];
            meshes++;
            if (target != null) {
                float[] to = target.parts.get(model.names[i]);
                if (to == null || to.length != points.length)
                    throw new IllegalArgumentException("incompatible morph " + model.names[i]);
                morph[i] = to;
            }
        }
        if (target != null && target.names().size() != meshes)
            throw new IllegalArgumentException("unexpected morph part");
        rest();
    }

    public Pose rest() { return apply(null,0,0); }
    public Pose sample(String animation, double seconds) { return sample(animation,seconds,0); }
    public Pose sample(String animation, double seconds, double blend) {
        Clip clip = model.clip(animation);
        return apply(clip,clip.local(seconds),blend);
    }

    public void draw(Sink sink, double x, double y, double z) {
        if (!Double.isFinite(previous)) throw new IllegalStateException("invalid pose");
        for (int i : model.drawOrder) sink.draw(model.names[i],output[i],x,y,z);
    }

    private Pose apply(Clip clip, double time, double blend) {
        if (clip == last && time == previous && blend == weight) return this;
        if (!(blend >= 0 && blend <= 1)) throw new IllegalArgumentException("morph weight");
        previous = Double.NaN;
        for (int i = 0; i < matrix.length; i++) {
            java.util.Arrays.fill(values,0);
            values[6] = values[7] = values[8] = values[12] = values[13] = values[14] = 1;
            Track[] tracks = clip == null ? null : clip.tracks[i];
            if (tracks != null) for (int j = 0; j < tracks.length; j++)
                if (tracks[j] != null) tracks[j].sample(time,values,j*3);
            local(matrix[i],model.pivots[i],values);
            if (model.parents[i] >= 0) compose(matrix[model.parents[i]],matrix[i]);
            if (output[i] != null) transform(i,blend);
        }
        previous = time;
        last = clip;
        weight = blend;
        return this;
    }

    private void transform(int bone, double blend) {
        double[] m = matrix[bone];
        float[] from = model.vertices[bone], to = morph[bone], out = output[bone];
        if (blend != 0 && to == null) throw new IllegalArgumentException("missing morph target");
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
