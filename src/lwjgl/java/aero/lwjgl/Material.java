package aero.lwjgl;

/** Reusable render state. The caller owns the texture for the lifetime of this material. */
public final class Material {
    public enum Blend { OPAQUE, CUTOUT, TRANSLUCENT, ADDITIVE }

    final int texture;
    final Blend blend;
    final boolean cull, lit;
    final float r, g, b, a;

    public Material(int texture) { this(texture,Blend.OPAQUE,true,false,0xffffffff); }

    public Material(int texture, Blend blend, boolean cull, boolean lit, int argb) {
        this.texture = texture;
        this.blend = java.util.Objects.requireNonNull(blend);
        this.cull = cull;
        this.lit = lit;
        a = (argb >>> 24)/255f;
        r = (argb >> 16 & 255)/255f;
        g = (argb >> 8 & 255)/255f;
        b = (argb & 255)/255f;
    }
}
