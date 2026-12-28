package aero;

/** Cyclic coordinate descent in each joint's parent frame. Scratch is allocated on first use. */
final class Reach {
    private final Model model;
    private final int[] chain;
    private final double[][] world;
    private final double[] point = new double[3], pivot = new double[3], q = new double[4];

    Reach(Model model) {
        this.model = model;
        chain = new int[model.names.length];
        world = new double[chain.length][12];
    }

    void solve(double[][] values, int tip, int root, double x, double y, double z, int passes, double eps) {
        if (passes < 1 || passes > 128 || !(eps >= 0) || !Double.isFinite(eps)
                || !Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z))
            throw new IllegalArgumentException("IK parameters");
        int n=0, joints=0;
        for (int i=tip; i>=0; i=model.parents[i]) {
            if (i == root) joints = n;
            chain[n++] = i;
        }
        if (joints == 0 || n > 128) throw new IllegalArgumentException("invalid chain");
        for (int k=n-1; k>=0; k--) calculate(values,k);
        // At full extension ordinary CCD only approaches a straight arm asymptotically.
        // Aim each link directly on the first pass, starting at the root.
        double length=0;
        Pose.locate(world[tip],model.pivots[tip],point);
        for (int k=1; k<=joints; k++) {
            int i=chain[k];
            Pose.locate(world[i],model.pivots[i],pivot);
            length+=distance(point[0]-pivot[0],point[1]-pivot[1],point[2]-pivot[2]);
            System.arraycopy(pivot,0,point,0,3);
        }
        boolean extend=distance(x-point[0],y-point[1],z-point[2])>=length-eps;
        for (int pass=0; pass<passes; pass++) {
            boolean straighten = extend && pass==0;
            for (int link=1; link<=joints; link++) {
                int k=straighten ? joints+1-link : link;
                int end=straighten ? chain[k-1] : tip;
                Pose.locate(world[end],model.pivots[end],point);
                double dx=x-point[0], dy=y-point[1], dz=z-point[2];
                if (end==tip && dx*dx+dy*dy+dz*dz <= eps*eps) return;
                int i=chain[k], parent=model.parents[i];
                Pose.locate(world[i],model.pivots[i],pivot);
                double ax=point[0]-pivot[0], ay=point[1]-pivot[1], az=point[2]-pivot[2];
                double bx=x-pivot[0], by=y-pivot[1], bz=z-pivot[2];
                if (parent >= 0) {
                    inverse(world[parent],ax,ay,az,point);
                    inverse(world[parent],bx,by,bz,pivot);
                    ax=point[0]; ay=point[1]; az=point[2];
                    bx=pivot[0]; by=pivot[1]; bz=pivot[2];
                }
                double la=distance(ax,ay,az), lb=distance(bx,by,bz);
                if (la < 1e-12 || lb < 1e-12) continue;
                ax/=la; ay/=la; az/=la;
                bx/=lb; by/=lb; bz/=lb;
                double u=ay*bz-az*by, v=az*bx-ax*bz, w=ax*by-ay*bx, r=1+ax*bx+ay*by+az*bz;
                if (r < 1e-12) {
                    if (Math.abs(ax) > .5) { u=-ay; v=ax; w=0; }
                    else { u=0; v=-az; w=ay; }
                    r=0;
                }
                Rotation.from(q,values[i],3);
                Rotation.prepend(u,v,w,r,q,values[i]);
                for (int j=k; j>=0; j--) calculate(values,j);
            }
        }
    }

    private static double distance(double x, double y, double z) { return Math.sqrt(x*x+y*y+z*z); }

    private void calculate(double[][] values, int k) {
        int i=chain[k];
        Pose.calculate(model,world,values[i],i);
    }

    private static void inverse(double[] m, double x, double y, double z, double[] v) {
        double a=m[0], b=m[1], c=m[2], d=m[4], e=m[5], f=m[6], g=m[8], h=m[9], i=m[10];
        double det=a*(e*i-f*h)+b*(f*g-d*i)+c*(d*h-e*g);
        if (Math.abs(det)<1e-14) throw new IllegalArgumentException("singular IK parent");
        v[0]=((e*i-f*h)*x+(c*h-b*i)*y+(b*f-c*e)*z)/det;
        v[1]=((f*g-d*i)*x+(a*i-c*g)*y+(c*d-a*f)*z)/det;
        v[2]=((d*h-e*g)*x+(b*g-a*h)*y+(a*e-b*d)*z)/det;
    }
}
