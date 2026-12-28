package aero;

/** Unit quaternions in xyzw order, with the same Z Y X convention as Pose. */
final class Rotation {
    private Rotation() {}

    static void from(double[] q, double[] v, int i) {
        double x = Math.toRadians(v[i])/2, y = Math.toRadians(v[i+1])/2, z = Math.toRadians(v[i+2])/2;
        double a = Math.cos(x), b = Math.sin(x), c = Math.cos(y), d = Math.sin(y);
        double e = Math.cos(z), f = Math.sin(z);
        q[0] = b*c*e-a*d*f;
        q[1] = a*d*e+b*c*f;
        q[2] = a*c*f-b*d*e;
        q[3] = a*c*e+b*d*f;
    }

    static void blend(double[] a, double[] b, double t, double[] v, int i) {
        double dot = a[0]*b[0]+a[1]*b[1]+a[2]*b[2]+a[3]*b[3];
        double k = 1-t, h = t;
        if (Math.abs(dot) < .999999) {
            double angle = Math.acos(Math.abs(dot)), sin = Math.sin(angle);
            k = Math.sin(angle*k)/sin;
            h = Math.sin(angle*h)/sin;
        }
        if (dot < 0) h = -h;
        euler(k*a[0]+h*b[0], k*a[1]+h*b[1], k*a[2]+h*b[2], k*a[3]+h*b[3], v, i);
    }

    static void prepend(double x, double y, double z, double w, double[] q, double[] v) {
        euler(w*q[0]+x*q[3]+y*q[2]-z*q[1], w*q[1]-x*q[2]+y*q[3]+z*q[0],
              w*q[2]+x*q[1]-y*q[0]+z*q[3], w*q[3]-x*q[0]-y*q[1]-z*q[2], v,3);
    }

    private static void euler(double x, double y, double z, double w, double[] v, int i) {
        double n = x*x+y*y+z*z+w*w;
        double pitch = 2*(w*y-z*x)/n;
        if (Math.abs(pitch) >= 1-1e-14) {
            v[i] = 0;
            v[i+1] = Math.copySign(90,pitch);
            v[i+2] = Math.toDegrees(2*Math.atan2(z,w));
        } else {
            v[i] = Math.toDegrees(Math.atan2(2*(w*x+y*z),n-2*(x*x+y*y)));
            v[i+1] = Math.toDegrees(Math.asin(pitch));
            v[i+2] = Math.toDegrees(Math.atan2(2*(w*z+x*y),n-2*(y*y+z*z)));
        }
    }
}
