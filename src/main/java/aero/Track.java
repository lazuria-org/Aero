package aero;

import java.util.*;
import static aero.Json.*;

/** Sorted vector keyframes. Parsing allocates once, sampling is allocation free. */
final class Track {
    private final double[] times;
    private final double[][] keys;
    private final String[] curves;

    private final double[][] orientations;

    Track(Object channel, double length, boolean rotation) {
        Map<String,Object> input = object(channel);
        if (input.isEmpty()) throw new IllegalArgumentException("empty track");
        TreeMap<Double,Object> sorted = new TreeMap<>();
        for (Map.Entry<String,Object> entry : input.entrySet()) {
            double t = Double.parseDouble(entry.getKey());
            if (t == 0) t = 0;
            if (!(t >= 0 && t <= length) || sorted.put(t, entry.getValue()) != null)
                throw new IllegalArgumentException("invalid key time " + t);
        }
        int n = sorted.size(), i = 0;
        times = new double[n];
        keys = new double[n][];
        curves = new String[n];
        orientations = rotation ? new double[n][4] : null;
        for (Map.Entry<Double,Object> entry : sorted.entrySet()) {
            times[i] = entry.getKey();
            Object item = entry.getValue();
            Map<String,Object> fields = item instanceof Map ? object(item) : Collections.emptyMap();
            Json.fields(fields,"value","interp");
            keys[i] = vector(fields.getOrDefault("value", item), 3);
            if (rotation) Rotation.from(orientations[i], keys[i], 0);
            curves[i] = text(fields.getOrDefault("interp","linear"));
            if (!curves[i].matches("step|linear|catmullrom|ease(In|Out|InOut)(Sine|Quad|Cubic|Quart|Quint|Circ|Expo|Back|Elastic|Bounce)"))
                throw new IllegalArgumentException("unknown interpolation " + curves[i]);
            i++;
        }
    }

    void sample(double time, double[] pose, int offset) {
        int i = Arrays.binarySearch(times,time);
        if (i < 0) i = Math.max(0, -i - 2);
        if (time <= times[i] || i == times.length - 1) {
            System.arraycopy(keys[i], 0, pose, offset, 3);
            return;
        }
        double t = (time - times[i]) / (times[i+1] - times[i]);
        if ("catmullrom".equals(curves[i])) {
            for (int k = 0; k < 3; k++) {
                double a = keys[Math.max(0,i-1)][k], b = keys[i][k], c = keys[i+1][k];
                double d = keys[Math.min(keys.length-1,i+2)][k];
                pose[offset+k] = b + 0.5*t*(c-a+t*(2*a-5*b+4*c-d+t*(3*(b-c)+d-a)));
            }
        } else {
            double weight = ease(curves[i], t);
            // Preserve authored full turns and the direction of exact half turns.
            if (orientations != null && weight != 0 && shortArc(keys[i],keys[i+1])) {
                Rotation.blend(orientations[i],orientations[i+1],weight,pose,offset);
                return;
            }
            for (int k = 0; k < 3; k++)
                pose[offset+k] = keys[i][k] * (1-weight) + keys[i+1][k] * weight;
        }
    }

    private static boolean shortArc(double[] a, double[] b) {
        return Math.abs(a[0]-b[0]) < 180 && Math.abs(a[1]-b[1]) < 180 && Math.abs(a[2]-b[2]) < 180;
    }

    private static double ease(String kind, double t) {
        if ("linear".equals(kind)) return t;
        if ("step".equals(kind)) return 0;
        if (kind.startsWith("easeInOut")) {
            return t < 0.5 ? in(kind,2*t)/2 : 1-in(kind,2*(1-t))/2;
        }
        if (kind.startsWith("easeIn")) return in(kind,t);
        if (kind.startsWith("easeOut")) return 1-in(kind,1-t);
        throw new IllegalArgumentException("unknown interpolation " + kind);
    }

    private static double in(String name, double t) {
        if (name.endsWith("Sine")) return 1 - Math.cos(Math.PI*t/2);
        if (name.endsWith("Quad")) return t*t;
        if (name.endsWith("Cubic")) return t*t*t;
        if (name.endsWith("Quart")) return t*t*t*t;
        if (name.endsWith("Quint")) return t*t*t*t*t;
        if (name.endsWith("Circ")) return 1 - Math.sqrt(1-t*t);
        if (name.endsWith("Expo")) return Math.pow(2,10*t-10);
        if (name.endsWith("Back")) return t*t*(2.70158*t-1.70158);
        if (name.endsWith("Elastic")) return -Math.pow(2,10*t-10)*Math.sin((10*t-10.75)*2*Math.PI/3);
        if (name.endsWith("Bounce")) {
            double x = 1-t, b = 0;
            if (x >= 2.5/2.75) { x -= 2.625/2.75; b = 0.984375; }
            else if (x >= 2/2.75) { x -= 2.25/2.75; b = 0.9375; }
            else if (x >= 1/2.75) { x -= 1.5/2.75; b = 0.75; }
            return 1-b-7.5625*x*x;
        }
        throw new IllegalArgumentException("unknown easing " + name);
    }
}
