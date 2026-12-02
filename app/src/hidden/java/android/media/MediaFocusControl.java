// Compile-only stub of a hidden platform class.
// Real implementation: AOSP frameworks/base/media/java/android/media/...
// Never shipped: lives in app/src/hidden (excluded from compilation); the Gradle
// "hiddenApiStubs" task compiles it into libs/framework-hidden.jar, used as a
// compileOnly dependency so the public android.jar stays authoritative.
package android.media;
import android.media.audiopolicy.AudioPolicy;

    /**
     * Fragment of the hidden class android.media.MediaFocusControl.BindingHelper.
     *
     * It only carries the signatures the service looks up by reflection, so the app does
     * not depend on the exact private AudioManager members an OEM ROM may have changed.
     */
public class MediaFocusControl {
    public static final class BindingHelper {
        private BindingHelper() {}

        public static int setFocusRequestResult(AudioFocusInfo afi, int requestResult,
                AudioPolicy policy) {
            throw new RuntimeException("stub");
        }

        public static int dispatchFocusChange(AudioFocusInfo afi, int focusChange,
                AudioPolicy policy) {
            throw new RuntimeException("stub");
        }
    }
}
