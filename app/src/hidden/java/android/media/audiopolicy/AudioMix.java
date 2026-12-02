// Compile-only stub of a hidden platform class.
// Real implementation: AOSP frameworks/base/media/java/android/media/...
// Never shipped: lives in app/src/hidden (excluded from compilation); the Gradle
// "hiddenApiStubs" task compiles it into libs/framework-hidden.jar, used as a
// compileOnly dependency so the public android.jar stays authoritative.
package android.media.audiopolicy;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;

// Slice of android.media.audiopolicy.AudioMix.
public class AudioMix {
    public static final int ROUTE_FLAG_RENDER = 0x1;
    public static final int ROUTE_FLAG_LOOP_BACK = 0x1 << 1;
    public static final int ROUTE_FLAG_LOOP_BACK_RENDER = ROUTE_FLAG_RENDER | ROUTE_FLAG_LOOP_BACK;
    public static final int MIX_TYPE_INVALID = -1;
    public static final int MIX_TYPE_PLAYERS = 0;
    public static final int MIX_TYPE_RECORDERS = 1;

    public static final class Builder {
        public Builder(AudioMixingRule rule) throws IllegalArgumentException { throw new RuntimeException("stub"); }
        public Builder setFormat(AudioFormat format) { throw new RuntimeException("stub"); }
        public Builder setRouteFlags(int routeFlags) { throw new RuntimeException("stub"); }
        public Builder setDevice(AudioDeviceInfo device) { throw new RuntimeException("stub"); }
        public AudioMix build() throws IllegalArgumentException { throw new RuntimeException("stub"); }
    }

    public AudioMixingRule getRule() { throw new RuntimeException("stub"); }
    public int getFormat() { throw new RuntimeException("stub"); }
    public int getRouteFlags() { throw new RuntimeException("stub"); }
    public AudioDeviceInfo getDevice() { throw new RuntimeException("stub"); }
    public int getMixingType() { throw new RuntimeException("stub"); }
}