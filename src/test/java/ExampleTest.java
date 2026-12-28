import aero.*;

public final class ExampleTest {
    public static void main(String[] args) throws Exception {
        Model press = Assets.of(ExampleTest.class).animated("/models/press.json");
        if (press.vertices()!=180) throw new AssertionError();
        Animator state = press.pose().animator().play("idle",0);
        int[] impacts={0};
        double[] position = new double[3];
        for (int tick=1; tick<=60; tick++) {
            state.play("work",.15).tick((t,kind,event,at) -> {
                if (!kind.equals("custom") || !event.equals("impact") || !at.equals("head"))
                    throw new AssertionError(event);
                impacts[0]++;
            });
            Pose pose = state.partial(0).apply();
            pose.locate("head",position);
            if (tick%20==8 && Math.abs(position[1]-.125)>.000001) throw new AssertionError("impact");
            pose.drawPart("shaft",(name,points,x,y,z) -> {
                float low = Float.POSITIVE_INFINITY;
                for (int i=1;i<points.length;i+=5) low = Math.min(low,points[i]);
                if (Math.abs(low-position[1]-.125)>.000001) throw new AssertionError("detached shaft");
            },0,0,0);
        }
        if (impacts[0]!=3) throw new AssertionError("impact count");
        System.out.println("Packaged press stayed connected over three cycles");
    }
}
