# Shizuku instantiates this class by name inside its app_process.
-keep class io.github.realeo1704.volumemixershizuku.shizuku.AudioMixerUserService {
    <init>(...);
}

# AIDL parcels cross the Shizuku process boundary.
-keep class io.github.realeo1704.volumemixershizuku.data.model.** { *; }
-keep class io.github.realeo1704.volumemixershizuku.IAudioMixerService$* { *; }
