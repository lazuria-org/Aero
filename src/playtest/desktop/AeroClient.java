import aero.*;
import aero.lwjgl.*;
import java.awt.*;
import java.io.*;
import java.lang.management.*;
import java.lang.reflect.Field;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.client.render.entity.*;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.animal.PigEntity;
import net.minecraft.world.World;
import org.lwjgl.opengl.Display;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL15.*;

/** Test-only client in a cloned world. Install a renderer on a unique test actor for this run. */
public final class AeroClient extends Minecraft {
    private static final int W=960,H=540;
    private static final Path PACK = Paths.get(System.getProperty("models"));
    private final ByteBuffer rgb = ByteBuffer.allocateDirect(W*H*3);

    private AeroClient(Canvas canvas) {
        super(null,canvas,null,W,H,false);
        session = new Session("AeroTrial","-");
    }

    public void handleCrash(net.minecraft.util.crash.CrashReport failed) { fail(failed.exception); }
    public void pauseGame() {}
    public void lockMouse() {}
    public void unlockMouse() {}
    public static void main(String[] args) { play(); }

    public static void play() {
        try {
            if (!Files.isRegularFile(Paths.get(".aero-test"))) throw new IllegalStateException();
            Frame frame = new Frame("Aero trial");
            frame.setUndecorated(true);
            frame.setFocusableWindowState(false);
            Canvas canvas = new Canvas();
            canvas.setPreferredSize(new Dimension(W,H));
            frame.add(canvas);
            frame.pack();
            new AeroClient(canvas).exercise();
            System.out.flush();
            Runtime.getRuntime().halt(0);
        } catch (Throwable t) { fail(t); }
    }

    private static void fail(Throwable t) { t.printStackTrace(); Runtime.getRuntime().halt(2); }
    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }

    private static final class Anchor extends PigEntity {
        Anchor(World world) { super(world); }
    }

    private static final class Machines extends EntityRenderer {
        final Renderer renderer = new Renderer(8);
        final Batch streamed = new Batch(4096,(v,count) -> {
            glBindBuffer(GL_ARRAY_BUFFER,0);
            glInterleavedArrays(GL_T2F_N3F_V3F,0,v);
            glDrawArrays(GL_TRIANGLES,0,count);
        });
        final Instances.Target reference = (pose,x,y,z) -> {
            glPushMatrix();
            glTranslated(x,y,z);
            streamed.begin();
            pose.draw(streamed,0,0,0);
            streamed.end();
            glPopMatrix();
        };
        final Instances machines;
        final Material skin;
        final Model model;
        final double cycle;
        int frame, count=1, hits, uploads;
        long elapsed, sampling, submission, samplingStart;
        private final Instances.Target single = (pose,x,y,z) -> {
            long now=System.nanoTime();
            sampling=now-samplingStart;
            renderer.draw(pose,x,y,z);
            submission=System.nanoTime()-now;
        };
        boolean stream, icon;
        Press press;
        Animator work;

        Machines(Model model, int texture) {
            this.model=model;
            this.skin = new Material(texture,Material.Blend.CUTOUT,false,false,0xffffffff);
            cycle=model.clip("working").length();
            machines = new Instances(model,8);
        }

        @Override public void render(Entity e,double x,double y,double z,float yaw,float partial) {
            if (press!=null) {
                press.begin();
                try { press.draw(work,0,1,x-.5,y-.5,z-.5); }
                finally { press.end(); }
                return;
            }
            if (count==0) return;
            long start=System.nanoTime();
            hits++;
            renderer.begin(skin);
            try {
                glPushMatrix();
                try {
                    glTranslated(x,y,z);
                    glRotated(22,0,1,0);
                    if (icon) renderer.icon(model.pose());
                    else drawMachines();
                } finally { glPopMatrix(); }
            } finally { renderer.end(); }
            elapsed+=System.nanoTime()-start;
        }

        private void drawMachines() {
            boolean tower=count>1;
            double scale = tower ? .075 : .65;
            glScaled(scale,scale,scale);
            machines.begin();
            for (int i=0; i<count; i++) {
                double t=(((i*5+frame)&7)/8.0+(frame%13)/256.0)*cycle;
                if (!tower) samplingStart=System.nanoTime();
                machines.draw(stream ? reference : tower ? renderer : single,"working",t,
                    tower ? (i%6-3)*3.2 : -1.5, tower ? (i/36-8)*4.2 : -2,
                    tower ? (i/6%6-3)*3.2 : -1.5);
            }
            check(machines.drawn()==count,"submission count");
            check(machines.sampled()<=Math.min(8,count),"phase count");
            if (!stream) check(renderer.draws()==count && renderer.uploads()<=8,"resident poses");
            uploads=renderer.uploads();
        }
    }

    @SuppressWarnings("unchecked")
    private void register(Machines machines) throws Exception {
        EntityRenderDispatcher d = EntityRenderDispatcher.INSTANCE;
        Object pig = d.getRenderer(PigEntity.class);
        for (Field f : EntityRenderDispatcher.class.getDeclaredFields()) if (Map.class.isAssignableFrom(f.getType())) {
            f.setAccessible(true);
            Map<Class<?>,Object> map = (Map<Class<?>,Object>)f.get(d);
            if (map.get(PigEntity.class)==pig && pig!=null) {
                machines.init(d);
                map.put(Anchor.class,machines);
                break;
            }
        }
        check(d.getRenderer(Anchor.class)==machines,"dispatcher");
        Anchor a=new Anchor(world);
        a.setPositionAndAngles(.5,91,5,0,0);
        a.lastX=a.prevX=a.x;
        a.lastY=a.prevY=a.y;
        a.lastZ=a.prevZ=a.z;
        check(world.addEntity(a),"actor");
    }

    private void renderFrame() {
        net.minecraft.util.math.Box.resetPool();
        net.minecraft.util.math.Vec3d.resetPool();
        gameRenderer.render(.5f);
    }

    private byte[] pixels() {
        renderFrame();
        rgb.clear();
        glReadPixels(0,0,W,H,GL_RGB,GL_UNSIGNED_BYTE,rgb);
        check(glGetError()==GL_NO_ERROR,"frame GL");
        byte[] image = new byte[rgb.remaining()];
        rgb.get(image);
        return image;
    }

    private static int difference(byte[] a, byte[] b) {
        int n=0;
        for(int i=0;i<a.length;i+=3) if(a[i]!=b[i] || a[i+1]!=b[i+1] || a[i+2]!=b[i+2]) n++;
        return n;
    }

    private void compare(Machines m) throws Exception {
        m.count=0;
        byte[] empty=pixels();
        byte[] first=null;
        for (int count : new int[]{1,576}) {
            m.count=count;
            for (int frame=0; frame<4; frame++) {
                m.frame=frame;
                m.stream=true;
                byte[] direct=pixels();
                m.stream=false;
                byte[] resident=pixels();
                int changed=difference(empty,resident), diff=difference(direct,resident);
                System.out.println("PIXELS "+count+" "+frame+" visible="+changed+" mismatch="+diff+" uploads="+m.uploads);
                check(changed>100 && diff==0,"image comparison");
                if (frame==0) first=resident;
                if (frame==3) check(difference(first,resident)>0,"stationary animation");
            }
        }
        m.count=1;
        m.icon=true;
        check(difference(empty,pixels())>100,"inventory");
        m.icon=false;
        m.count=0;
        check(difference(empty,pixels())==0,"restored world");
        check(m.hits>0,"missing callback");
        try (Press press = new Press(Assets.of(Press.class))) {
            m.press=press;
            m.work=press.createMachine();
            byte[] open=pixels();
            int[] events={0};
            for (int i=0;i<8;i++) press.tick(m.work,true,(time,kind,name,locator) -> events[0]++);
            byte[] shut=pixels();
            int visible=difference(empty,open), travel=difference(open,shut);
            check(visible>100 && travel>100 && events[0]==1,"packaged press");
            check(difference(shut,pixels())==0 && events[0]==1,"press repeat");
            System.out.println("PRESS visible="+visible+" moved="+travel+" events="+events[0]);
        } finally { m.press=null; m.work=null; }
        check(difference(empty,pixels())==0,"world after press");
    }

    private void state(Machines m) {
        int id=glGenBuffers();
        glBindBuffer(GL_ARRAY_BUFFER,id);
        glMatrixMode(GL_PROJECTION);
        glDisable(GL_DEPTH_TEST);
        glEnable(GL_BLEND);
        int texture=glGetInteger(GL_TEXTURE_BINDING_2D);
        for (Material.Blend blend : Material.Blend.values()) {
            m.renderer.begin(new Material(0,blend,true,true,0x80aabbcc));
            try {
                m.renderer.brightness(.5f);
                m.renderer.draw(m.model.pose(),0,0,-1,20,1);
                try { m.renderer.draw(m.model.pose(),Double.NaN,0,0); throw new AssertionError(); }
                catch (IllegalArgumentException expected) { /* end must still restore state */ }
            } finally { m.renderer.end(); }
            check(glGetInteger(GL_ARRAY_BUFFER_BINDING)==id && glGetInteger(GL_MATRIX_MODE)==GL_PROJECTION
                    && !glIsEnabled(GL_DEPTH_TEST) && glIsEnabled(GL_BLEND)
                    && glGetInteger(GL_TEXTURE_BINDING_2D)==texture && glGetError()==0,"GL state");
        }
        glBindBuffer(GL_ARRAY_BUFFER,0);
        glDeleteBuffers(id);
        glEnable(GL_DEPTH_TEST);
        glDisable(GL_BLEND);
        glMatrixMode(GL_MODELVIEW);
        m.renderer.clear();
    }

    private static final java.util.List<GarbageCollectorMXBean> COLLECTORS=ManagementFactory.getGarbageCollectorMXBeans();
    private static long gc() {
        long ms=0;
        for (int i=0;i<COLLECTORS.size();i++) ms+=COLLECTORS.get(i).getCollectionTime();
        return ms;
    }

    private void profile(Machines m) throws Exception {
        int n=Integer.getInteger("frames",240);
        try (PrintWriter out=new PrintWriter("frames.tsv","UTF-8")) {
            out.println("machines\tframe\tcallback_ns\tgame_ns\tpresent_ns\tgc_ms\tuploads\tpath\tsingle_pose_ns\tsingle_submit_ns");
            int[] cases=Boolean.getBoolean("direct") ? new int[]{0,1,576,-576} : new int[]{0,1,576};
            for (int test : cases) {
                int count=Math.abs(test);
                m.stream=test<0;
                String path=m.stream ? "direct" : "resident";
                long[] times=new long[n], cost=new long[n];
                m.count=count;
                for (int i=-32; i<n; i++) {
                    m.elapsed=m.sampling=m.submission=0;
                    m.uploads=0;
                    m.hits=0;
                    m.frame=i+32;
                    long gc=gc(), start=System.nanoTime();
                    renderFrame();
                    glFinish();
                    long game=System.nanoTime();
                    Display.update();
                    long end=System.nanoTime();
                    check(m.hits==(count==0 ? 0 : 1),"callback count");
                    check(glGetError()==0,"render error");
                    if (i<0) continue;
                    times[i]=end-start;
                    cost[i]=m.elapsed;
                    out.println(count+"\t"+i+"\t"+m.elapsed+"\t"+(game-start)+"\t"+(end-game)+"\t"+(gc()-gc)
                            +"\t"+m.uploads+"\t"+path+"\t"+m.sampling+"\t"+m.submission);
                }
                Arrays.sort(times); Arrays.sort(cost);
                int p99=(int)Math.ceil(.99*n)-1;
                System.out.println("MEASURE "+path+" "+count+" frames="+n+" callback_ns="+cost[n/2]+"/"+cost[p99]
                        +" frame_ns="+times[n/2]+"/"+times[p99]+" max_ns="+times[n-1]);
            }
            check(!out.checkError(),"frame report");
        }
    }

    private void exercise() throws Exception {
        running=true;
        init();
        Display.setVSyncEnabled(false);
        System.out.println("GPU "+glGetString(GL_RENDERER)+" "+width+"x"+height);
        check(width==W && height==H,"surface");
        options.musicVolume=options.soundVolume=0;
        options.fpsLimit=0;
        options.viewDistance=3;
        options.hideGui=true;
        options.advancedOpengl=false;
        interactionManager=new SurvivalInteractionManager(this);
        startGame("world","world",777777L);
        openScreen(null);
        paused=false;
        world.setAllowedMobSpawns(false,false);
        player.setPositionAndAngles(.5,91,.5,0,0);
        player.lastX=player.prevX=player.x;
        player.lastY=player.prevY=player.y;
        player.lastZ=player.prevZ=player.z;
        player.lastYaw=player.yaw=player.lastPitch=player.pitch=0;
        camera=player;
        Assets assets=new Assets(path -> Files.newInputStream(PACK.resolve(path.substring(1))));
        Model machine=assets.animated("/MegaCrusher.obj");
        check(machine.vertices()==5472,"fixture");
        try (InputStream file=Files.newInputStream(PACK.resolve("retronism_megacrusher.png"));
             Texture texture=Texture.load(file,Texture.Origin.BOTTOM_LEFT)) {
            long setup=System.nanoTime();
            Machines m=new Machines(machine,texture.id());
            System.out.println("SETUP_NS "+(System.nanoTime()-setup));
            long second=System.nanoTime();
            new Renderer(1).close();
            System.out.println("SECOND_NS "+(System.nanoTime()-second));
            try {
                register(m);
                state(m);
                renderFrame();
                for (int i=0;!worldRenderer.compileChunks(player,false);i++) check(i<10000,"terrain");
                for (int i=0;i<60;i++) renderFrame();
                compare(m);
                profile(m);
            } finally { m.renderer.close(); }
        }
        check(glGetError()==GL_NO_ERROR,"release");
        System.out.println("AERO_PASS");
    }
}
