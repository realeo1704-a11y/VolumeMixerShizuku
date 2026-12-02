# Changelog

## 0.2.0 — 2026-12-02

- **Routing per-app (sperimentale).** Ogni app può essere agganciata a una uscita diversa
  (speaker, cuffie, Bluetooth A2DP/LE, USB, HDMI) tramite `AudioPolicy.setUidDeviceAffinity`
  su una policy dinamica con una mix di re-rendering per device, tenuta viva da una
  `AudioTrack` muta. Tornare a `Uscita di sistema` rilascia tutto con **Sgancia**.
- **Schermata di scelta uscita** al tocco del chip nella card: elenco delle uscite realmente
  disponibili, stato di applicazione e note operative. Sostituisce la vecchia sheet, che su
  alcune build non riceveva i tocchi.
- **Riproduci due app insieme (sperimentale).** Politica di audio focus esterna: il servizio
  concede ogni richiesta di focus, così due app possono suonare contemporaneamente
  (es. Spotify in cuffia e YouTube Music nello speaker).
- Stato del routing per app nella card: `Agganciata`, `In attesa` (basta riavviare la
  riproduzione), `Non supportata`, `Fallita` con il motivo.
- La lista delle uscite ora esclude i device che non possono ospitare una mix (telephony,
  remote submix, echo reference): prima comparivano e facevano fallire l’aggancio.
- Il servizio shell non compare più nel mixer e non può essere instradato su se stesso;
  quando l’app viene chiusa il servizio rilascia mix e affinity e termina.
- Documentazione aggiornata: architettura del routing, limiti reali e verifica su emulatore.

## 0.1.0 — 2026-12-02

- Prima alpha pubblica.
- Elenco delle sessioni audio attive con nome, icona, stato e output corrente; le sessioni
  non multimediali, inattive o mai avviate vengono filtrate.
- Nomi leggibili per le uscite audio (Speaker, Earpiece, Bluetooth, HDMI…).
- Volume indipendente per app tramite `PlayerProxy.setVolume`.
- Mute/ripristino rapido e persistenza del volume per UID.
- UserService AIDL eseguito da Shizuku con controllo del chiamante.
- UI Compose Material 3 con onboarding per installazione, avvio, permesso e reconnect.
- Localizzazione italiana e inglese.
- Documentazione dei limiti del routing per-app su AOSP.
