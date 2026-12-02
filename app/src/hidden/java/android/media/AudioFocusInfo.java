// Compile-only stub of a hidden platform class.
// Real implementation: AOSP frameworks/base/media/java/android/media/...
// Never shipped: lives in app/src/hidden (excluded from compilation); the Gradle
// "hiddenApiStubs" task compiles it into libs/framework-hidden.jar, used as a
// compileOnly dependency so the public android.jar stays authoritative.
package android.media;
import android.os.Parcel;
import android.os.Parcelable;

// Slice of android.media.AudioFocusInfo (only what the service calls).
// It deliberately does not reference AudioAttributes: that class lives in
// android.jar, which javac cannot load while compiling these stubs.
public final class AudioFocusInfo implements Parcelable {
    public int describeContents() { throw new RuntimeException("stub"); }
    public void writeToParcel(Parcel dest, int flags) { throw new RuntimeException("stub"); }
    public String getClientId() { throw new RuntimeException("stub"); }
    public String getPackageName() { throw new RuntimeException("stub"); }
    public int getGainRequest() { throw new RuntimeException("stub"); }
    public int getLossReceived() { throw new RuntimeException("stub"); }
    public int getSdkTarget() { throw new RuntimeException("stub"); }
    public int getFlags() { throw new RuntimeException("stub"); }
    public int getUid() { throw new RuntimeException("stub"); }
}
