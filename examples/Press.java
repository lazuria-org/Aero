import aero.*;
import aero.lwjgl.*;
import java.io.IOException;

/** One resource owner for a mod. Create it on the render thread while loading assets. */
public final class Press implements AutoCloseable {
    private final Renderer renderer;
    private final Model model;
    private final Material enamel = new Material(0,Material.Blend.OPAQUE,true,false,0xff30b6a0);

    public Press(Assets assets) throws IOException {
        model = assets.animated("/models/press.json");
        renderer = new Renderer(16);
    }

    public Animator createMachine() {
        return model.pose().animator().play("idle",0);
    }

    /** Call from the client tick. The mod maps the event name to its own sound or effect. */
    public void tick(Animator machine, boolean powered, Clip.Listener events) {
        machine.play(powered ? "work" : "idle",.15).tick(events);
    }

    /** Batch machines already visible in the same render pass. Coordinates are camera relative. */
    public void begin() { renderer.begin(enamel); }

    public void draw(Animator machine, float partial, float light, double x, double y, double z) {
        renderer.brightness(light);
        renderer.draw(machine.partial(partial).apply(),x,y,z);
    }

    public void end() { renderer.end(); }
    @Override public void close() { renderer.close(); }
}
