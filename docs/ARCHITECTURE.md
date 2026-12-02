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

## 5. Routing per-app

La prima analisi di AOSP 14 (tenuta per memoria) diceva: IAudioService non ha un
setOutputDeviceForUid stabile, il routing è per strategy/attributi, e MODIFY_AUDIO_ROUTING
da solo non basta. È vero, ma esiste un'eccezione: **AudioPolicy dinamica con affinity per UID**.

### 5.1 Meccanismo

```kotlin
AudioPolicy.Builder(context)
    .addMix(AudioMix(rule(USAGE_MEDIA, USAGE_GAME), AudioMix.ROUTE_FLAG_RENDER, format,
                     AudioMix.MIX_TYPE_PLAYERS, attrs, device /* AudioDeviceAttributes */))
    .setLooper(looper)
    .build()                       // registra la policy: POLICY_STATUS_REGISTERED == 2
policy.setUidDeviceAffinity(uid, listOf(deviceInfo))   // MODIFY_AUDIO_ROUTING
```

setUidDeviceAffinity non "sposta" un player: aggiunge un EXCLUDE_UID ai mix degli altri
device e un mix dedicato verso quello scelto. Il client viene instradato al **prossimo**
player che crea, perché AudioPolicyService valuta le mix alla start() di ogni AudioTrack.

### 5.2 Perché serve una AudioTrack muta

Un AudioMix esiste solo finché qualche player è instradato dentro di esso: se nessun player
lo usa, AudioPolicyService lo rimuove e l'affinity diventa inerte. Il servizio crea quindi
una AudioTrack PCM 16 bit 48 kHz, volume 0, con setPreferredDevice(device) e la tiene in
play() (UidRouteApplier). La traccia muta è ciò che rende il routing prospettico e stabile.

### 5.3 Selezione del device

I mix vanno creati solo per **sink che possono ospitarne uno**. AudioDeviceInfo.isSink
non è affidabile da shell (in emulatore TYPE_USB_DEVICE risultava isSink == false e,
quando veniva comunque elencato, l'aggancio falliva con "Device 18 is not available").
isRoutableSink() filtra con !isSource e scarta TYPE_REMOTE_SUBMIX e TYPE_TELEPHONY:
la stessa lista alimenta la schermata di scelta, quindi la UI non propone più uscite che
non possono essere instradate.

### 5.4 Ciclo di vita e sicurezza

- Il servizio gira in modalità **daemon** (`UserServiceArgs.daemon(true)`): il processo
  `:audio_mixer` sopravvive alla morte del processo dell’app, quindi mix, affinity e focus
  policy restano attivi mentre l’utente ascolta in un’altra app. È la correzione del
  comportamento 0.2.0, dove la morte del client rilasciava tutto e la card mostrava
  «Riprova».
- Il client passa un `IBinder` token (`attachClient`) solo per sapere quando l’app sparisce:
  `linkToDeath` ora chiama `onClientGone()`, che tiene le route e programma uno spegnimento
  pigro (`IDLE_SHUTDOWN_MS`, 10 minuti) solo se non resta nulla da servire. Un nuovo token
  annulla lo spegnimento.
- `shutdown()` (version change, unbind di Shizuku, idle) rilascia appliers, mix e policy e
  poi `halt(0)`.
- `setUidRoute` rifiuta `Process.myUid()`: il servizio shell non instrada sé stesso (le sue
  tracce mute finirebbero in un’altra uscita e la renderebbero smorzata).
- `getSessions` marca `isOwnProcess` e la UI esclude quella riga dal mixer.
- La chiave di una route è `type/address` (`AudioDeviceAttributes`), non il solo tipo: due
  cuffie Bluetooth condividono `TYPE_BLUETOOTH_A2DP` e prima veniva scelta sempre la prima.
- Quando entra una nuova uscita la policy viene ricostruita: `UidRouteApplier.rebind()`
  riregistra l’affinity e ricrea la traccia muta di ogni app già agganciata, così il primo
  routing non decade aggiungendo il secondo (Spotify in cuffia + YouTube Music sullo
  speaker).
- L’app salva `uid -> type/address` in `RoutePreferences` e lo riapplica al reconnect se il
  servizio è stato ricreato (riavvio di Shizuku, aggiornamento, reboot): il mixer torna
  com’era senza riconfigurare nulla.

### 5.5 Focus audio esterno (riproduzione simultanea)

```kotlin
AudioPolicy.Builder(context)
    .setIsAudioFocusPolicy(true)
    .setAudioPolicyFocusListener(listener)   // onAudioFocusRequest(AudioFocusInfo, int)
    .build()
audioManager.registerAudioPolicy(policy)
// per ogni richiesta:
policy.setFocusRequestResult(focusInfo, AudioManager.AUDIOFOCUS_REQUEST_GRANTED, null)
```

Mediaserver non gestisce più il focus da sé: le richieste arrivano alla policy, che le
concede tutte. È globale sul dispositivo finché la policy è registrata, e per questo è un
interruttore esplicito marcato sperimentale.

Lo stato dell’interruttore è salvato in `VolumePreferences` e riconciliato a ogni
connessione: se il servizio viene ricreato la policy torna attiva da sola, senza che
l’utente debba riattivarla (o peggio, senza che due app tornino a darsi il turno).

### 5.6 Limiti reali

- Un player già attivo non si sposta: va in pausa e riavviato (la UI lo dice esplicitamente).
- Mix di re-rendering: effetti spaziali/offload possono alterare la resa.
- Uscite Bluetooth: compaiono quando sono collegate; la lista si aggiorna durante il
  polling e ogni voce è identificata da tipo + indirizzo. Scollegando un device l’aggancio
  resta e la card segnala che l’uscita non è disponibile.
- Due uscite dello stesso tipo restano distinte, ma **una stessa app non può essere
  duplicata su due uscite**: `setUidDeviceAffinity` interpreta la lista come «una di
  queste», e ogni player ha una sola uscita. La combinazione cuffie + speaker si ottiene
  con due app diverse, una per uscita.
  device va fatto **Sgancia** + riaggancio.
- Su build OEM che ignorano l'affinity, lo stato diventa UNSUPPORTED/FAILED con il note
  dell'errore nella card; il servizio logga `Policy status after affinity: <n>`.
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
