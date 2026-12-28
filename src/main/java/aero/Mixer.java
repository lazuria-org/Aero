package aero;

/** Ordered local-space layers. Owned and reused by one Pose. */
public final class Mixer {
    private static final double[] REST = {0,0,0, 0,0,0, 1,1,1, 0,0,0, 1,1,1};
    private final Pose pose;
    private final Model model;
    final double[][] values;
    private final double[] sample = new double[15], a = new double[4], b = new double[4];
    private final boolean[] selected;
    private Reach solver;
    private double[][] first;

    Mixer(Pose pose) {
        this.pose = pose;
        model = pose.model;
        values = new double[model.names.length][15];
        selected = new boolean[values.length];
    }

    Mixer reset() { base(null,0); return this; }

    void base(Clip clip, double time) {
        for (int i=0; i<values.length; i++) {
            double[] v = values[i];
            System.arraycopy(REST,0,v,0,15);
            Track[] row = clip == null ? null : clip.tracks[i];
            if (row != null) for (int k=0; k<row.length; k++)
                if (row[k] != null) row[k].sample(time,v,3*k);
        }
    }

    void fade(double[][] from, double weight) {
        for (int i=0; i<values.length; i++) {
            double[] to = values[i];
            for (int j=0; j<15; j+=3) combine(to,from[i],j,weight,false);
        }
    }

    /** Blend only authored channels. Other channels keep their previous value. */
    public Mixer layer(String name, double seconds, double weight) {
        return blend(name,seconds,weight,false,-1);
    }

    public Mixer layer(String name, double seconds, double weight, String root) {
        return blend(name,seconds,weight,false,model.index(root));
    }

    public Mixer add(String name, double seconds, double weight) {
        return blend(name,seconds,weight,true,-1);
    }

    public Mixer add(String name, double seconds, double weight, String root) {
        return blend(name,seconds,weight,true,model.index(root));
    }

    /** Set the base to a blend of two complete poses, filling missing channels with rest values. */
    public Mixer between(String low, String high, double seconds, double weight) {
        if (!(weight >= 0 && weight <= 1)) throw new IllegalArgumentException("blend weight");
        Clip left = model.clip(low), right = model.clip(high);
        if (weight < 1) base(left,left.local(seconds));
        if (weight == 0) return this;
        if (weight < 1) {
            if (first == null) first = new double[values.length][15];
            for (int i=0;i<values.length;i++) System.arraycopy(values[i],0,first[i],0,15);
        }
        base(right,right.local(seconds));
        if (weight < 1) fade(first,1-weight);
        return this;
    }

    private Mixer blend(String name, double seconds, double weight, boolean add, int root) {
        if (!(weight >= 0 && weight <= 1)) throw new IllegalArgumentException("layer weight");
        Clip clip = model.clip(name);
        double time = clip.local(seconds);
        if (weight == 0) return this;
        for (int i=0; i<values.length; i++) {
            if (root >= 0) {
                int parent = model.parents[i];
                selected[i] = root == i || (parent >= 0 && selected[parent]);
                if (!selected[i]) continue;
            }
            Track[] row = clip.tracks[i];
            if (row == null) continue;
            for (int k=0; k<row.length; k++) if (row[k] != null) {
                row[k].sample(time,sample,3*k);
                combine(values[i],sample,3*k,weight,add);
            }
        }
        return this;
    }

    private void combine(double[] dest, double[] src, int j, double w, boolean add) {
        if (!add && w == 1) System.arraycopy(src,j,dest,j,3);
        else if (j == 3 && !add) {
            Rotation.from(a,dest,j);
            Rotation.from(b,src,j);
            Rotation.blend(a,b,w,dest,j);
        } else {
            for (int k=j; k<j+3; k++) dest[k] += w*(src[k]-(add ? REST[k] : dest[k]));
        }
    }

    public Mixer move(String bone, double x, double y, double z) { return offset(bone,0,x,y,z); }
    public Mixer turn(String bone, double x, double y, double z) { return offset(bone,3,x,y,z); }

    private Mixer offset(String bone, int j, double x, double y, double z) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z))
            throw new IllegalArgumentException("non-finite offset");
        double[] v = values[model.index(bone)];
        v[j] += x; v[j+1] += y; v[j+2] += z;
        return this;
    }

    /** Aim the tip pivot at a model-space point in blocks. Unreachable goals keep the last iterate. */
    public Mixer reach(String tip, String root, double x, double y, double z, int passes, double tolerance) {
        if (solver == null) solver = new Reach(model);
        solver.solve(values,model.index(tip),model.index(root),x,y,z,passes,tolerance);
        return this;
    }

    public Pose apply() { return apply(0); }
    public Pose apply(double morph) { pose.commit(morph); return pose; }
}
