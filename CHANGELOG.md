# Changelog

## 0.3.1 — 2026-12-02

- **Nuovo pulsante «Riavvia»** sulla card, accanto allo stato dell’uscita. Compare quando
  l’app sta suonando e la traccia attuale non è ancora sull’uscita scelta: mette in pausa e
  riprende l’app, che così ricrea il player e adotta il nuovo device.
- **Il riavvio è automatico all’aggancio.** Se l’app sta riproducendo, il servizio chiede
  alla sua media session di rifare il player subito, invece di aspettare che l’utente metta
  in pausa a mano. Se l’app non espone una media session, il pulsante ripiega sui tasti
  media globali (pausa + play).
- Formattazione uniforme dei sorgenti Kotlin (ktfmt, stile Kotlin ufficiale).

## 0.3.0 — 2026-12-02

- **Il routing sopravvive all’uscita dall’app.** Il servizio shell ora gira in modalità
  daemon: chiudere l’app (o il suo processo) non rilascia più mix e affinity, quindi la
  musica non si interrompe e tornando nell’app le card non mostrano più “Riprova”. Il
  processo si spegne da solo dieci minuti dopo l’ultimo uso, o quando Shizuku lo riavvia.
- **Le uscite si distinguono per tipo *e* indirizzo.** Due cuffie Bluetooth (o due casse)
  condividono `TYPE_BLUETOOTH_A2DP`: prima veniva scelta sempre la prima, ora il routing
  usa l’indirizzo HAL del device selezionato, in UI e nel servizio.
- **Si possono agganciare più app insieme, ognuna su un’uscita diversa.** Quando una nuova
  uscita entra nella policy le altre app vengono ri-registrate e la loro traccia muta viene
  ricreata: il primo aggancio non decade più aggiungendo il secondo (Spotify in cuffia +
  YouTube Music sullo speaker).
- **Il selettore uscite si aggiorna da solo.** Se colleghi le cuffie mentre l’app è aperta
  compaiono senza riavviare nulla, e la scelta corrente è evidenziata per indirizzo.
- **Le scelte vengono ricordate.** UID e uscita finiscono nelle preferenze: se Shizuku o il
  telefono si riavviano, alla prima riapertura le app vengono riagganciate alle stesse
  uscite e la politica di focus viene riattivata, senza rifare tutto a mano.
- **La politica di focus è persistente.** L’interruttore “Riproduci due app insieme”
  ricorda lo stato e lo ripristina quando il servizio viene ricreato.
- Diagnostica del servizio più pulita (niente più dump dei device a ogni aggancio fallito).

## 0.2.0 — 2026-12-02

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
