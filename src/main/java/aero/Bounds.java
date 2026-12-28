package aero;

/** Rest bounds in blocks. Animated extents may exceed this box. */
public final class Bounds {
    private final double[] low = {Double.MAX_VALUE,Double.MAX_VALUE,Double.MAX_VALUE};
    private final double[] high = {-Double.MAX_VALUE,-Double.MAX_VALUE,-Double.MAX_VALUE};

    Bounds(Mesh mesh) {
        for (float[] data : mesh.parts.values()) {
            for (int i=0; i<data.length; i+=Mesh.STRIDE) {
                for (int k=0; k<3; k++) {
                    low[k] = Math.min(low[k],data[i+k]);
                    high[k] = Math.max(high[k],data[i+k]);
                }
            }
        }
    }

    public double width() { return high[0]-low[0]; }
    public double height() { return high[1]-low[1]; }
    public double depth() { return high[2]-low[2]; }
    public double centerX() { return (high[0]+low[0])/2; }
    public double centerY() { return (high[1]+low[1])/2; }
    public double centerZ() { return (high[2]+low[2])/2; }
    public double diameter() { return Math.sqrt(width()*width()+height()*height()+depth()*depth()); }
}
