package io.github.realeo1704.volumemixershizuku;

import io.github.realeo1704.volumemixershizuku.data.model.AudioSessionInfo;
import io.github.realeo1704.volumemixershizuku.data.model.AudioOutputInfo;

/**
 * Binder exposed by the shell-UID UserService. Every method checks that the caller
 * belongs to the VolumeMixerShizuku package.
 */
interface IAudioMixerService {
    List<AudioSessionInfo> getSessions();
    List<AudioOutputInfo> getOutputs();
    void setUidVolume(int uid, float volume);
    float getUidVolume(int uid);
    int getCapabilities();
    String getDiagnostics();
}
