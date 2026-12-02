// Compile-only stub of a hidden platform class.
// Real implementation: AOSP frameworks/base/media/java/android/media/...
// Never shipped: lives in app/src/hidden (excluded from compilation); the Gradle
// "hiddenApiStubs" task compiles it into libs/framework-hidden.jar, used as a
// compileOnly dependency so the public android.jar stays authoritative.
package android.media.audiopolicy.audio;
import android.media.AudioAttributes;

// Slice of the newer android.media.audiopolicy.audio.AudioMixingRule used by AudioPolicy.
public class AudioMixingRule {
    public static final int RULE_MATCH_ATTRIBUTE_USAGE = 0x1;
    public static final int RULE_MATCH_UID = 0x1 << 2;

    public static class Builder {
        public Builder() {}
    }
}