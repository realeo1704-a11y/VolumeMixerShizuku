# VolumeMixerShizuku

> Un mixer di volume in stile Windows per Android: volume indipendente per ogni app,
> senza root, usando Shizuku (UID 2000) e le API audio nascoste di AOSP.

![Android 10+](https://img.shields.io/badge/Android-10%2B-3DDC84?logo=android&logoColor=white)
![Kotlin 2.0](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![Shizuku 13.1.5](https://img.shields.io/badge/Shizuku-13.1.5-8A2BE2)

**Versione:** `0.3.1` · **Stato:** alpha · **Package:** `io.github.realeo1704.volumemixershizuku`

---

## Screenshot

| Mixer (IT) | Muto | Scelta uscita | Info e diagnostica |
| --- | --- | --- | --- |
| ![Mixer](docs/screenshot-main-it.png) | ![Muto](docs/screenshot-muted.png) | ![Routing](docs/screenshot-routing-it.png) | ![Info](docs/screenshot-about-it.png) |

> Catture da emulatore AOSP Android 14 con Shizuku avviato via ADB; l’app audio di test è
> temporanea e non fa parte del repository.

---

## In breve

VolumeMixerShizuku mostra le app che stanno riproducendo audio e permette di regolare
il loro volume in modo indipendente. Ogni slider agisce su un moltiplicatore di volume
applicato ai player audio dell’app, tramite un piccolo servizio AIDL eseguito da Shizuku
con i privilegi della shell Android.

| Funzionalità | Stato |
| --- | --- |
| Elenco automatico delle sessioni audio attive (solo uso MEDIA/GAME, con filtro su idle/stop) | ✅ |
| Etichetta, icona e stato riproduzione/pausa per app | ✅ |
| Volume indipendente per UID/app | ✅ |
| Mute/ripristino rapido | ✅ |
| Persistenza del volume tra riavvii | ✅ |
| Uscita audio corrente mostrata per app | ✅ |
| Routing per-app verso speaker/Bluetooth/USB/BLE | 🧪 sperimentale (da 0.2.0) |
| Più app insieme su uscite diverse (es. cuffie + speaker) | 🧪 sperimentale (da 0.3.0) |
| Riproduzione simultanea di più app (focus audio) | 🧪 sperimentale (da 0.2.0) |
| Routing e focus ricordati dopo la chiusura dell’app o il riavvio del servizio | ✅ (da 0.3.0) |

> **Nota:** dalla 0.2.0 ogni app può essere agganciata a un’uscita diversa — per esempio
> Spotify nel Bluetooth e YouTube Music nello speaker del telefono. Funziona con le API
> privilegiate di AOSP tramite Shizuku, è marcata **sperimentale** nella UI e ha limiti
> precisi descritti in [Routing per-app (sperimentale)](#routing-per-app-sperimentale).

---

## Verifica della build 0.3.0

- Compilazione debug/release e test unitari JVM (`./gradlew :app:testDebugUnitTest :app:assembleRelease`).
- **Sopravvivenza all’uscita dall’app** provata su emulatore AOSP Android 14 (API 34) con
  Shizuku avviato via ADB: con `am force-stop` sull’app il processo `:audio_mixer` resta
  attivo, il log mostra `Client died, keeping routes alive`, la sessione audio continua e
  `dumpsys audio` mostra ancora `External focus policy` con il player `uid 10197` attivo.
  Riaprendo l’app le card tornano con l’uscita agganciata e nessun «Riprova».
- **Ripristino automatico**: uccidendo il processo shell (simulazione di riavvio del
  servizio) e riaprendo l’app, il nuovo servizio riceve di nuovo `Route uid=10197 ->
  Speaker` e `Focus policy registered` senza toccare la UI.
- **Non verificato**: instradamento su uscite Bluetooth fisiche e su due uscite BT
  contemporanee (l’emulatore non espone cuffie o casse Bluetooth), e il comportamento su
  build OEM modificate.
- Test end-to-end su emulatore AOSP Android 14 (API 34) con Shizuku avviato via ADB:
  binding del `UserService`, comparsa della sessione `USAGE_MEDIA`, modifica del volume
  verificata nel gain del mixer di AudioFlinger e riapplicazione del valore dopo la
  riconnessione del servizio.
- Il test ha usato un’app audio temporanea (non inclusa nel repository). Non sostituisce
  una verifica su dispositivi fisici e build OEM diverse.
---

## Come funziona

```text
┌─────────────────────────────┐
│ Compose UI / MainViewModel  │
└──────────────┬──────────────┘
               │ AIDL
┌──────────────▼──────────────┐
│ VolumeMixerShizuku (app UID)│
│ ShizukuController + Repo    │
└──────────────┬──────────────┘
               │ Shizuku.bindUserService
┌──────────────▼──────────────┐
│ UserService (shell UID 2000)│
│ AudioManager + reflection   │
└──────────────┬──────────────┘
               │ Binder
┌──────────────▼──────────────┐
│ system_server / AudioService│
│ AudioPlaybackConfiguration  │
│ IPlayer / PlayerProxy       │
└─────────────────────────────┘
```

1. L’app verifica che Shizuku sia installato, che il binder sia attivo e di avere il
   permesso `moe.shizuku.manager.permission.API_V23`.
2. `Shizuku.bindUserService()` avvia un processo `app_process` con UID 2000 e carica
   `AudioMixerUserService`, che implementa l’interfaccia AIDL del progetto.
3. Il servizio chiama `AudioManager.getActivePlaybackConfigurations()`. La shell possiede
   `MODIFY_AUDIO_ROUTING`, quindi riceve i dati completi (UID, PID, player ID, device).
4. Per ogni configurazione usa la reflection per ottenere il `PlayerProxy` nascosto e chiama
   `setVolume(float)`. Il valore è un moltiplicatore `0.0…1.0` applicato a quel player.
5. La UI raggruppa le sessioni per UID e mostra una card per app. Lo slider aggiorna tutte
   le sessioni di quell’UID, con debounce verso il binder.

Il dettaglio tecnico, incluse le firme nascoste usate e l’analisi del routing, è in
[`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md).

---

## Requisiti

- Android **10 o superiore** (`minSdk 29`, `targetSdk 35`).
- [Shizuku](https://shizuku.rikka.app/) installato e **in esecuzione** (via ADB, debug
  wireless o root).
- Autorizzazione concessa a Volume Mixer quando Shizuku la richiede.
- Nessun root richiesto dall’app: Shizuku può girare anche in modalità ADB/shell.

### Avvio rapido

1. Installa Shizuku e avvialo seguendo la [guida ufficiale](https://shizuku.rikka.app/guide/setup/).
2. Installa l’APK dalla pagina [Releases](https://github.com/realeo1704-a11y/VolumeMixerShizuku/releases/latest).
3. Apri Volume Mixer e tocca **Concedi accesso**.
4. Avvia la riproduzione in un’altra app e torna al mixer.

Shizuku deve restare attivo. Se il telefono viene riavviato, riavvia anche Shizuku:
l’app mostra lo stato **Offline** finché il binder non torna disponibile.

---

## Build

Toolchain usata:

- JDK **17**
- Android SDK **35** (build-tools 35)
- Gradle **8.9**
- AGP **8.7.3**, Kotlin **2.0.21**, Compose BOM **2024.12.01**

```bash
export JAVA_HOME="/path/to/jdk17"
export ANDROID_HOME="/path/to/Android/Sdk"

./gradlew :app:assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

Su Windows:

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat :app:assembleDebug
```

Per una build release:

```bash
./gradlew :app:assembleRelease
```

La configurazione alpha firma la release con la **chiave debug locale**, così l’APK è
installabile. Non è una firma adatta alla distribuzione su Play Store: per una release
pubblica serve una keystore dedicata e `signingConfigs.release` in `app/build.gradle.kts`.

---

## Permessi e sicurezza

| Permesso | Dove | Perché |
| --- | --- | --- |
| `moe.shizuku.manager.permission.API_V23` | App | Consente di usare l’API di Shizuku |
| `android.permission.MODIFY_AUDIO_SETTINGS` | App | Coerenza con il contesto audio; le chiamate privilegiate avvengono nel servizio shell |
| `android.permission.QUERY_ALL_PACKAGES` | App | Risolve nome/icona delle app con sessioni audio |
| `MODIFY_AUDIO_ROUTING` | **Non richiesto dall’app** | È signature-level; lo UID 2000 la possiede già tramite Shizuku |

La sicurezza del binder è nel servizio, non solo nella UI:

- ogni metodo AIDL chiama `enforceCaller()`;
- `Binder.getCallingUid()` viene risolto con `PackageManager.getPackagesForUid()` e deve
  corrispondere al package dell’app;
- il servizio non espone comandi shell, non scrive file arbitrari e non accetta parcelable
  di classi non previste;
- non ci sono `Service` o `BroadcastReceiver` esportati; l’unico componente esportato è il
  `ShizukuProvider` richiesto dalla libreria, protetto dal permesso di Shizuku.

Il codice non sfrutta vulnerabilità: usa le API privilegiate che l’utente ha già scelto di
delegare a Shizuku. Revocando il permesso da Shizuku, l’app smette di funzionare.

L’app non ha il permesso `INTERNET`, non contiene analytics e non invia dati: nomi e icone
delle app vengono risolti localmente solo per la UI.

---

## Routing per-app (sperimentale)

Tocca il **chip dell’uscita** nella card dell’app: si apre una schermata con tutte le uscite
del dispositivo (speaker, cuffie cablate, Bluetooth A2DP/LE, USB, HDMI) e con **Uscita di
sistema** per tornare alla situazione normale.

Come funziona, in sintesi (dettagli in [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md)):

1. Il servizio shell crea una `AudioPolicy` dinamica con una mix `MIX_TYPE_PLAYERS` per ogni
   uscita, limitata a `USAGE_MEDIA`/`USAGE_GAME`.
2. `AudioPolicy.setUidDeviceAffinity(uid, [device])` aggancia quella app a quella mix,
   escludendola dalle altre.
3. Una `AudioTrack` silenziosa con `setPreferredDevice()` tiene attiva la mix, altrimenti
   AudioPolicyService la libera quando nessun player la usa.

### Limiti che restano

- **La traccia già in corso non si sposta da sola.** Android instrada un player quando
  viene creato: scegliendo l’uscita il servizio mette in pausa e riprende l’app per farla
  ricreare, e sulla card compare **Riavvia** proprio per rifarlo a mano se l’app non
  reagisce. Il chip passa da `In attesa` ad `Agganciata` quando il nuovo player parte.
- **Serve un’uscita realmente presente.** Le cuffie Bluetooth compaiono quando sono
  collegate, e la lista si aggiorna da sola mentre l’app è aperta. Ogni uscita è
  identificata da tipo **e indirizzo**, quindi due dispositivi dello stesso tipo restano
  distinguibili. Se scolleghi un device l’aggancio resta, ma la card segnala che l’uscita
  non è disponibile finché non lo ricolleghi.
- **Mix di re-rendering.** Funziona con il playback stereo standard; app con effetti
  spaziali/offload possono suonare diverse o non spostarsi.
- **Non è un routing hardware.** Non crea sink virtuali: sposta l’app su un’uscita che esiste
  già. Per un vero routing per-app con metering non basta lo UID 2000.
- **Sperimentale.** Su build OEM con `AudioService`/`AudioPolicyService` modificate la
  chiamata può essere rifiutata: in quel caso la card mostra `Non supportata` e la
  diagnostica (Info → copia) riporta l’errore.

### Riproduci due app insieme

Android dà il focus audio a una sola app: quando Spotify parte, YouTube Music si mette in
pausa. L’interruttore **Riproduci due app insieme** registra il servizio come *audio focus
policy* esterna e concede ogni richiesta di focus (`AudioPolicy.setFocusRequestResult`),
così i due player restano attivi contemporaneamente — ed è il presupposto per mandarne uno
nelle cuffie e l’altro nello speaker.

È **globale**: mentre è attivo riguarda tutte le app del dispositivo, quindi anche due
app che normalmente si darebbero il turno suoneranno insieme. Se non ti serve più,
spegni l’interruttore.

Lo stato dell’interruttore viene ricordato: se Shizuku o il servizio si riavviano, alla
prima riapertura la politica viene riregistrata da sola.

### Cuffie e speaker insieme

Con la politica di focus attiva puoi tenere due app in riproduzione, ognuna su un’uscita
diversa — per esempio Spotify sulle cuffie Bluetooth e YouTube Music sullo speaker del
telefono:

1. collega le cuffie (e, se vuoi, la seconda uscita) e apri il mixer;
2. apri il selettore della prima app e scegli le cuffie, poi quello della seconda e scegli
   lo speaker;
3. metti in pausa e riprendi ciascuna app una volta: Android applica l’uscita quando il
   player viene creato.

Una cosa che Android non permette, e che qui non viene simulata: **la stessa app non può
suonare su due uscite contemporaneamente**. `setUidDeviceAffinity` accetta più device solo
come alternativa («una di queste»), non come duplicazione, e ogni player ha una sola uscita.
Per avere la stessa musica su cuffie e cassa servono due app (o una cattura loopback, che
aggiunge latenza e non è implementata).

---
## Struttura del progetto

```text
app/
├── src/main/aidl/…/IAudioMixerService.aidl      # contratto binder
├── src/main/aidl/…/data/model/*.aidl           # parcelable
├── src/main/java/…/
│   ├── MainActivity.kt
│   ├── VolumeMixerApplication.kt               # AppContainer
│   ├── data/                                   # repository + preferenze
│   ├── shizuku/                                # controller + UserService
│   └── ui/                                     # Compose, ViewModel, tema
└── src/main/res/                               # stringhe IT/EN, tema, icona
```

---

## Limiti noti

- Il moltiplicatore del player è **write-only**: Android non permette di rileggerlo.
  Il mixer ricorda l’ultimo valore impostato; se l’app cambia volume internamente, il
  valore mostrato può non coincidere con quello effettivo.
- Il volume è applicato a tutte le sessioni attive di un UID. App con più player
  (es. più video) condividono lo stesso slider.
- Se il processo UserService muore (riavvio di Shizuku, kill dell’OEM, revoca permesso),
  il moltiplicatore viene perso. Al reconnect l’app riapplica i valori salvati.
- Le app possono ricreare il player audio; il servizio riapplica il volume al ciclo di
  polling successivo, ma può esserci un breve ritardo. Una nuova sessione creata dopo
  l’ultimo tocco sullo slider può partire a volume pieno finché non viene riapplicato.
- Alcuni produttori modificano `AudioService` o bloccano le API nascoste: in quel caso lo
  slider può risultare non controllabile e la diagnostica aiuta a capire l’errore.
- Non è un mixer di canali hardware: non controlla volume di sistema, notifiche o
  chiamate separatamente.
- La UI è pensata per l’uso in primo piano; il polling si ferma quando l’Activity non è
  visibile.

---

## Riferimenti tecnici

- [Shizuku API](https://github.com/RikkaApps/Shizuku-API) — `bindUserService`, AIDL,
  permessi e provider.
- [AndroidHiddenApiBypass](https://github.com/LSPosed/AndroidHiddenApiBypass) — esenzione
  dalle restrizioni hidden API nel processo UserService.
- [AOSP `AudioPlaybackConfiguration`](https://cs.android.com/android/platform/superproject/+/android-14.0.0_r1:frameworks/base/media/java/android/media/AudioPlaybackConfiguration.java)
  — `getPlayerProxy`, UID/PID, player ID.
- [AOSP `IPlayer.aidl`](https://cs.android.com/android/platform/superproject/+/android-14.0.0_r1:frameworks/av/media/libaudioclient/aidl/android/media/IPlayer.aidl)
  — `setVolume(float)` è `oneway`.
- [AOSP `AudioManager`](https://cs.android.com/android/platform/superproject/+/android-14.0.0_r1:frameworks/base/media/java/android/media/AudioManager.java)
  — `getActivePlaybackConfigurations()`.
- [AOSP Shell manifest](https://cs.android.com/android/platform/superproject/+/android-14.0.0_r1:frameworks/base/packages/Shell/AndroidManifest.xml)
  — permessi audio dello UID 2000.
- [AOSP `AudioPolicy`](https://cs.android.com/android/platform/superproject/+/android-14.0.0_r1:frameworks/base/media/java/android/media/audiopolicy/AudioPolicy.java)
— `Builder.addMix`, `setUidDeviceAffinity`, `setIsAudioFocusPolicy`.
- [AOSP `AudioMixingRule`](https://cs.android.com/android/platform/superproject/+/android-14.0.0_r1:frameworks/base/media/java/android/media/audiopolicy/AudioMixingRule.java)
— regole per UID/attributi/device.
- Ispirazione e verifica dell’approccio: [yume-chan/VolumeManager](https://github.com/yume-chan/VolumeManager).

---

## Licenza

MIT. Vedi [`LICENSE`](LICENSE).

VolumeMixerShizuku non è affiliato a Rikka, Shizuku, Google o Android.
