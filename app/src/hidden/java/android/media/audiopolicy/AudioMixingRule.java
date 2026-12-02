// Compile-only stub of a hidden platform class.
// Real implementation: AOSP frameworks/base/media/java/android/media/audiopolicy/AudioMixingRule.java
// Never shipped: lives in app/src/hidden (excluded from compilation); the Gradle
// "hiddenApiStubs" task compiles it into libs/framework-hidden.jar, used as a
// compileOnly dependency so the public android.jar stays authoritative.
package android.media.audiopolicy;

import android.media.AudioAttributes;

// Slice of android.media.audiopolicy.AudioMixingRule.
public class AudioMixingRule {
    public static final int RULE_MATCH_ATTRIBUTE_USAGE = 0x1;
    public static final int RULE_MATCH_ATTRIBUTE_CAPTURE_PRESET = 0x1 << 1;
    public static final int RULE_MATCH_UID = 0x1 << 2;
    public static final int RULE_MATCH_USERID = 0x1 << 3;

    public int getRuleMask() { throw new RuntimeException("stub"); }

    public static class Builder {
        public Builder() {}

        public Builder addRule(AudioAttributes attributes, int rule) throws IllegalArgumentException {
            throw new RuntimeException("stub");
        }

        public Builder excludeRule(AudioAttributes attributes, int rule) throws IllegalArgumentException {
            throw new RuntimeException("stub");
        }

        public Builder addMixRule(int rule, Object property) throws IllegalArgumentException {
            throw new RuntimeException("stub");
        }

        public Builder excludeMixRule(int rule, Object property) throws IllegalArgumentException {
            throw new RuntimeException("stub");
        }

        public AudioMixingRule build() { throw new RuntimeException("stub"); }
    }
}
