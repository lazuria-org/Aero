/** A real loader entry point in the disposable client. */
public final class mod_AeroCheck extends BaseMod {
    public mod_AeroCheck() {
        if (Boolean.getBoolean("forge")) {
            try {
                Class.forName("forge.MinecraftForge")
                    .getMethod("versionDetectStrict",String.class,int.class,int.class,int.class)
                    .invoke(null,"Aero",1,0,6);
            } catch (ReflectiveOperationException failed) { throw new AssertionError(failed); }
            System.out.println("AERO_FORGE 1.0.6");
        }
        System.out.println("AERO_MODLOADER");
    }

    public String Version() { return "1.0"; }
}
