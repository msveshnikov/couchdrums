import com.google.mediapipe.formats.proto.LandmarkProto;
import com.google.mediapipe.tasks.core.*;
import com.google.mediapipe.tasks.vision.core.RunningMode;
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker;
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker;

/** Goes through the start of the trackers in the shrunk library as far as a computer can: to the first call of native code. */
public class Probe {
    interface Job { void run() throws Throwable; }
    static int bad = 0;
    static void step(String name, boolean toNative, Job j) {
        String r;
        try { j.run(); r = toNative ? null : "ok"; if (r == null) r = "ok, went through"; }
        catch (Throwable t) { Throwable x = t; while (x.getCause() != null) x = x.getCause();
            if (toNative && x instanceof UnsatisfiedLinkError && x.getMessage().contains("mediapipe")) r = "ok, reached native code: " + x.getMessage();
            else { bad++; r = "FAILS: " + x; for (int i = 0; i < Math.min(6, x.getStackTrace().length); i++) r += "\n      at " + x.getStackTrace()[i]; } }
        System.out.println(name + ": " + r);
    }
    /** Any package manager will do: it is only asked for the version of the app. */
    static android.content.pm.PackageManager packages() {
        try { return (android.content.pm.PackageManager) Class.forName("Packages").getDeclaredConstructor().newInstance(); } catch (Exception e) { throw new IllegalStateException(e); }
    }
    public static void main(String[] a) {
        for (String c : new String[]{"Graph", "PacketGetter", "PacketCreator", "Packet", "AndroidPacketCreator"}) step(c, false, () -> Class.forName("com.google.mediapipe.framework." + c));
        step("landmark messages", false, () -> { LandmarkProto.NormalizedLandmarkList l = LandmarkProto.NormalizedLandmarkList.newBuilder().addLandmark(LandmarkProto.NormalizedLandmark.newBuilder().setX(.5f).setY(.25f).setVisibility(.9f)).build();
            LandmarkProto.NormalizedLandmarkList b = LandmarkProto.NormalizedLandmarkList.parseFrom(l.toByteArray()); if (b.getLandmark(0).getY() != .25f) throw new IllegalStateException("lost"); });
        android.content.Context c = new android.content.ContextWrapper(null) {
            @Override public android.content.Context getApplicationContext() { return this; } @Override public String getPackageName() { return "x"; }
            @Override public android.content.pm.PackageManager getPackageManager() { return packages(); } @Override public java.io.File getCacheDir() { return new java.io.File("/tmp"); } };
        step("hands", true, () -> HandLandmarker.createFromOptions(c, HandLandmarker.HandLandmarkerOptions.builder().setBaseOptions(BaseOptions.builder().setModelAssetPath("hand.task").build()).setRunningMode(RunningMode.VIDEO).setNumHands(2).setMinHandDetectionConfidence(.3f).build()));
        step("body", true, () -> PoseLandmarker.createFromOptions(c, PoseLandmarker.PoseLandmarkerOptions.builder().setBaseOptions(BaseOptions.builder().setModelAssetPath("pose.task").build()).setRunningMode(RunningMode.VIDEO).setNumPoses(1).build()));
        System.exit(bad);
    }
}
