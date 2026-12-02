// Compile-only stub of a hidden platform class.
// Real implementation: AOSP frameworks/base/media/java/android/media/...
// Never shipped: the file lives in app/src/hidden (excluded from compilation);
// the Gradle "hiddenApiStubs" task compiles it into libs/framework-hidden.jar,
// which the app uses as a compileOnly dependency.
package android.media;
import android.os.Parcel;
import android.os.Parcelable;

// Slice of android.media.AudioDeviceAttributes (only what the app calls).
public final class AudioDeviceAttributes implements Parcelable {
    public int describeContents() { throw new RuntimeException("stub"); }
    public void writeToParcel(Parcel dest, int flags) { throw new RuntimeException("stub"); }
    public AudioDeviceAttributes(AudioDeviceInfo deviceInfo) { throw new RuntimeException("stub"); }
    public AudioDeviceAttributes(int type, String address) { throw new RuntimeException("stub"); }
    public AudioDeviceAttributes(int role, int type, String address) { throw new RuntimeException("stub"); }
    public int getType() { throw new RuntimeException("stub"); }
    public String getAddress() { throw new RuntimeException("stub"); }
    public int getRole() { throw new RuntimeException("stub"); }
    public String getName() { throw new RuntimeException("stub"); }
}