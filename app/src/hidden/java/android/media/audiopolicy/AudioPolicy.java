// Compile-only stub of a hidden platform class.
// Real implementation: AOSP frameworks/base/media/java/android/media/...
// Never shipped: lives in app/src/hidden (excluded from compilation); the Gradle
// "hiddenApiStubs" task compiles it into libs/framework-hidden.jar, used as a
// compileOnly dependency so the public android.jar stays authoritative.
package android.media.audiopolicy;
import android.content.Context;
import android.media.AudioDeviceInfo;
import android.media.AudioFocusInfo;
import android.media.AudioManager;
import android.os.Looper;

import java.util.List;

// Slice of android.media.audiopolicy.AudioPolicy: the external audio policy API plus
// the hidden per-UID device affinity used for per-app routing.
public class AudioPolicy {
    public static final int POLICY_STATUS_UNREGISTERED = 1;
    public static final int POLICY_STATUS_REGISTERED = 2;
    public static final int FOCUS_POLICY_DUCKING_IN_APP = 0;
    public static final int FOCUS_POLICY_DUCKING_IN_POLICY = 1;

    private AudioPolicy() { throw new RuntimeException("stub"); }

    public static class Builder {
        public Builder(Context context) { throw new RuntimeException("stub"); }
        public Builder addMix(AudioMix mix) throws IllegalArgumentException { throw new RuntimeException("stub"); }
        public Builder setLooper(Looper looper) throws IllegalArgumentException { throw new RuntimeException("stub"); }
        public Builder setIsAudioFocusPolicy(boolean isFocusPolicy) { throw new RuntimeException("stub"); }
        public Builder setIsTestFocusPolicy(boolean isTestFocusPolicy) { throw new RuntimeException("stub"); }
        public void setAudioPolicyFocusListener(AudioPolicyFocusListener l) { throw new RuntimeException("stub"); }
        public void setAudioPolicyStatusListener(AudioPolicyStatusListener l) { throw new RuntimeException("stub"); }
        public AudioPolicy build() { throw new RuntimeException("stub"); }
    }

    public int attachMixes(List<AudioMix> mixes) { throw new RuntimeException("stub"); }
    public int detachMixes(List<AudioMix> mixes) { throw new RuntimeException("stub"); }

    public boolean setUidDeviceAffinity(int uid, List<AudioDeviceInfo> devices) { throw new RuntimeException("stub"); }
    public boolean removeUidDeviceAffinity(int uid) { throw new RuntimeException("stub"); }
    public boolean setUserIdDeviceAffinity(int userId, List<AudioDeviceInfo> devices) { throw new RuntimeException("stub"); }
    public boolean removeUserIdDeviceAffinity(int userId) { throw new RuntimeException("stub"); }

    public int getFocusDuckingBehavior() { throw new RuntimeException("stub"); }
    public int setFocusDuckingBehavior(int behavior) { throw new RuntimeException("stub"); }

    public int getStatus() { throw new RuntimeException("stub"); }

    public static abstract class AudioPolicyFocusListener {
        public void onAudioFocusRequest(AudioFocusInfo afi, int requestResult) {}
        public void onAudioFocusAbandon(AudioFocusInfo afi) {}
    }

    public static abstract class AudioPolicyStatusListener {
        public void onStatusChange() {}
        public void onMixStateUpdate(AudioMix mix) {}
    }
}