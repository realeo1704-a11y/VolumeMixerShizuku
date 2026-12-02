package io.github.realeo1704.volumemixershizuku;

import io.github.realeo1704.volumemixershizuku.data.model.AudioSessionInfo;
import io.github.realeo1704.volumemixershizuku.data.model.AudioOutputInfo;
import io.github.realeo1704.volumemixershizuku.data.model.RouteStatusInfo;

/**
 * Binder exposed by the shell-UID UserService. Every method checks that the caller
 * belongs to the VolumeMixerShizuku package.
 */
interface IAudioMixerService {
    /** Registers the app binder so the shell service exits when the app process dies. */
    void attachClient(IBinder token);
    List<AudioSessionInfo> getSessions();
    List<AudioOutputInfo> getOutputs();
    void setUidVolume(int uid, float volume);
    float getUidVolume(int uid);
    int getCapabilities();
    String getDiagnostics();

    /** Pins one app to the given output device, creating the audio policy on first use. */
    RouteStatusInfo setUidRoute(int uid, int deviceType, String deviceAddress, float volume);
    RouteStatusInfo clearUidRoute(int uid);

    /** Pause + play the app's own media session so the next AudioTrack picks the route up. */
    RouteStatusInfo restartUidPlayback(int uid);

    List<RouteStatusInfo> getRouteStatus();

    /** Registers the audio-focus policy that lets several media apps play at once. */
    String setSimultaneousPlayback(boolean enabled);
    boolean getSimultaneousPlayback();
}
