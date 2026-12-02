# Architettura e note AOSP

Questo documento descrive le scelte tecniche di VolumeMixerShizuku e i limiti incontrati
nello studio di Android 14 (AOSP `android-14.0.0_r1`).

## 1. Shizuku: dal permesso al processo shell

Shizuku è un’app che avvia un server Binder con UID 2000 (shell) sfruttando ADB, debug
wireless o root. Le app client non ricevono un modo per eseguire comandi arbitrari:
ottengono un’API Binder mediata da un permesso runtime.

Il flusso implementato in `ShizukuController` è:

```text
app launch
  │
  ├─ ShizukuProvider (manifest, authority <applicationId>.shizuku)
  │     └─ riceve il binder dal server Shizuku
  ├─ Shizuku.addBinderReceivedListenerSticky(...)
  ├─ Shizuku.pingBinder()
  ├─ Shizuku.checkSelfPermission()
  │     └─ se manca: Shizuku.requestPermission(REQUEST_CODE)
  └─ Shizuku.bindUserService(USER_SERVICE_ARGS, connection)
        └─ app_process, UID 2000, classe AudioMixerUserService
```

Il `UserServiceArgs` è configurato con:

- `.daemon(false)` — il servizio non deve sopravvivere come daemon indipendente;
- `.processNameSuffix("audio_mixer")` — nome del processo riconoscibile;
- `.debuggable(BuildConfig.DEBUG)`;
- `.version(BuildConfig.VERSION_CODE)` — Shizuku ricrea il servizio quando la versione cambia.

In Shizuku 13 il costruttore preferito del servizio riceve un `Context` dell’app. Il
fallback senza argomenti crea un contesto di sistema con:

```kotlin
val activityThreadClass = Class.forName("android.app.ActivityThread")
val activityThread = activityThreadClass.getMethod("systemMain").invoke(null)
val context = activityThreadClass.getMethod("getSystemContext")
    .invoke(activityThread) as Context
```

La classe del servizio è mantenuta da ProGuard/R8 perché Shizuku la carica per nome.

## 2. AIDL

Il contratto è minimale e tipizzato:

```aidl
interface IAudioMixerService {
    List<AudioSessionInfo> getSessions();
    List<AudioOutputInfo> getOutputs();
    void setUidVolume(int uid, float volume);
    float getUidVolume(int uid);
    int getCapabilities();
    String getDiagnostics();
}
```

`AudioSessionInfo` e `AudioOutputInfo` sono `@Parcelize`. Il servizio non restituisce
oggetti AOSP (non serializzabili e legati al processo), ma un modello stabile.

I metodi bloccanti vengono chiamati dal repository su `Dispatchers.IO`; la UI non esegue
mai binder call sul main thread.

### Controllo del chiamante

Ogni metodo inizia con:

```kotlin
val caller = Binder.getCallingUid()
val packages = packageManager.getPackagesForUid(caller)
require(packages?.contains(BuildConfig.APPLICATION_ID) == true)
```

Il controllo è nel processo privilegiato, quindi non può essere aggirato modificando
l’APK client. Lo UID della stessa app è ammesso per evitare problemi durante il binding.

## 3. Lettura delle sessioni

`AudioManager.getActivePlaybackConfigurations()` restituisce `AudioPlaybackConfiguration`.
Se il chiamante non possiede `MODIFY_AUDIO_ROUTING`, i campi identificativi vengono
anonimizzati. Lo UID 2000 di Shizuku possiede quel permesso tramite il package
`com.android.shell` (non tramite una richiesta dell’app).

Campi letti con reflection, con fallback sui nomi dei campi:

| Metodo nascosto | Campo di fallback | Uso |
| --- | --- | --- |
| `getClientUid()` | `mClientUid` | raggruppamento per app |
| `getClientPid()` | `mClientPid` | diagnostica |
| `getPlayerInterfaceId()` | `mPlayerIId` | chiave del player |
| `getPlayerState()` | `mPlayerState` | playing/paused |
| `getPlayerProxy()` | — | controllo volume |
| `getAudioDeviceInfo()` | `mDeviceId` | device corrente |

La reflection cerca prima i metodi pubblici (`javaClass.methods`), poi i campi dichiarati
lungo la gerarchia. Questo copre le differenze tra versioni e alcune build OEM.

La lista mostrata è volutamente limitata ai player **multimediali**:

- `AudioAttributes.USAGE_MEDIA` e `USAGE_GAME`;
- stato `STARTED`, oppure `PAUSED` se il player ha già suonato da quando il servizio è attivo;
- gli stati `IDLE`/`STOPPED` e gli usi di sistema (suonerie, notifiche, chiamate) vengono
  scartati. Evita che Phone, System UI o Settings compaiano come falsi “player in pausa”.

Stati considerati:

- `PLAYER_STATE_STARTED = 2` → **Playing**
- `PLAYER_STATE_PAUSED = 3` → **Paused** (solo se già visto in riproduzione)
- `PLAYER_STATE_RELEASED = 0` → scartato

## 4. Applicazione del volume

Il punto chiave è `AudioPlaybackConfiguration.getPlayerProxy()`, che restituisce un
`PlayerProxy` il cui metodo nascosto è:

```java
// frameworks/av/media/libaudioclient/aidl/android/media/IPlayer.aidl
oneway void setVolume(float vol);
```

`setVolume` non modifica lo stream di sistema: imposta il volume del **player**, un
moltiplicatore applicato dal framework. È esattamente ciò che serve per un mixer per-app.

Il servizio:

1. mantiene `volumeByUid: Map<Int, Float>`;
2. per ogni configurazione confronta il player ID con `lastAppliedByPlayer`;
3. applica solo se il target è cambiato;
4. non tocca il player quando il target è `1.0` e l’utente non ha mai spostato lo slider,
   così l’app mantiene il proprio volume interno;
5. clampa sempre `0.0…1.0`.

Quando l’utente sposta lo slider, `setUidVolume(uid, value)` applica il valore a tutte le
sessioni attive di quell’UID e lo memorizza per le sessioni future.

### Perché non si può leggere il volume

`PlayerProxy` non espone un getter del moltiplicatore. `getUidVolume` restituisce quindi
l’ultimo valore scritto dal mixer, non una lettura dal player. Questa scelta è esplicita e
documentata nella UI.

### Ciclo di vita

Shizuku può terminare il processo UserService. In quel caso:

- il binder muore;
- `ShizukuController` imposta `NotRunning`/`Error`;
- la UI mostra lo stato offline;
- al reconnect `MainViewModel` riapplica i volumi salvati in `SharedPreferences`.

I volumi sono indicizzati per UID Android. Un UID può cambiare in caso di reinstallazione
dell’app, quindi le preferenze vecchie possono diventare orfane: non causano errori,
vengono semplicemente riapplicate solo se lo UID ricompare.

## 5. Routing per-app: cosa manca

La richiesta “scegli l’uscita per ogni app” è stata analizzata su AOSP 14. Il quadro:

- `IAudioService` espone routing per **strategy** (`setPreferredDevicesForStrategy`) e
  policy di prodotto, non un `setOutputDeviceForUid`.
- `AudioPolicy` decide in base ad attributi/uso/prodotto; non esiste un mapping stabile
  “UID → device” modificabile da shell.
- Il permesso `MODIFY_AUDIO_ROUTING` consente operazioni privilegiate, ma non crea
  un’API per-client.
- Gli hook per-client presenti in alcune build non fanno parte dell’interfaccia stabile e
  cambiano con le release/OEM.

Una soluzione reale richiederebbe di sostituire o estendere la policy audio (helper nativo,
AudioPolicy custom, modifica di sistema). È fuori dallo scope di un’app Shizuku-only e
non sarebbe portabile. La UI mostra quindi:

- il device corrente ricavato dalla sessione;
- l’elenco dei device di uscita disponibili;
- una spiegazione del limite, senza controlli finti.

## 6. UI e ciclo di vita

- Compose Material 3, edge-to-edge, tema chiaro/scuro e dynamic color su Android 12+.
- `MainViewModel` espone un unico `StateFlow<MainUiState>`.
- Polling ogni 1,5 s **solo** quando l’Activity è in `STARTED`; si ferma in `onStop`.
- Le modifiche allo slider sono debounced di 90 ms prima della binder call.
- Icone e label delle app sono risolte una volta e messe in cache.
- Gli errori di binding/permesso sono stati espliciti; la diagnostica è copiabile.

## 7. Test manuale consigliato

1. Avvia Shizuku via ADB/debug wireless.
2. Apri l’app, concedi il permesso.
3. Apri YouTube o un player e avvia la riproduzione.
4. Verifica che la card compaia e che lo slider agisca solo su quell’app.
5. Metti in pausa: lo stato deve diventare **Paused** entro il polling successivo.
6. Riavvia Shizuku: l’app deve tornare offline e riconnettersi senza crash.
7. Ruota lo schermo e verifica che slider/stato restino coerenti.

## 8. Riferimenti

- [Shizuku-API](https://github.com/RikkaApps/Shizuku-API)
- [AndroidHiddenApiBypass](https://github.com/LSPosed/AndroidHiddenApiBypass)
- [AOSP AudioPlaybackConfiguration](https://cs.android.com/android/platform/superproject/+/android-14.0.0_r1:frameworks/base/media/java/android/media/AudioPlaybackConfiguration.java)
- [AOSP IPlayer.aidl](https://cs.android.com/android/platform/superproject/+/android-14.0.0_r1:frameworks/av/media/libaudioclient/aidl/android/media/IPlayer.aidl)
- [AOSP AudioService](https://cs.android.com/android/platform/superproject/+/android-14.0.0_r1:frameworks/base/services/core/java/com/android/server/audio/AudioService.java)
- [yume-chan/VolumeManager](https://github.com/yume-chan/VolumeManager)
