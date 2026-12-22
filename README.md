# Eco Mapello per Android

Calendario indipendente e non ufficiale per la raccolta differenziata a Mapello (BG), a cura di **Itera Labs Srl**. L’app non rappresenta il Comune di Mapello né Silea. Per variazioni e comunicazioni fanno fede le fonti del servizio.

L’app mostra cosa esporre la sera e quando avverrà il ritiro. Include calendario fino al 31 dicembre 2027, guida alla raccolta, promemoria per materiale, correzioni personali ed esportazione in formato iCalendar. Il widget è disponibile sui dispositivi compatibili. Su Android TV si usa il telecomando.

Questa edizione ha identificativo `io.iteralabs.ecocalendario.offline`. Funziona dal primo avvio senza connessione e senza servizi Google. Non ha un modulo per orologi. Le preferenze di un’altra edizione già installata non vengono trasferite. Usare un solo promemoria per evitare avvisi doppi.

## Guida e codici degli imballaggi

Nella 1.3.0 puoi scrivere un componente per riga, anche con codici come `PET-01`, `PAP:22` e `GL–70`. Conferma le eventuali correzioni suggerite e tocca «Verifica i materiali». Per esempio, un tappo e una bottiglia vanno descritti separatamente anche quando finiscono nello stesso sacco. Usa questa funzione solo per imballaggi vuoti e senza simboli di pericolo.

La fotocamera posteriore è facoltativa. Il riconoscimento degli oggetti propone un termine da cercare nella guida. L’edizione destinata a F-Droid usa il lettore Java integrato per leggere un codice alla volta. Centra il codice nella fascia e controlla la bozza prima di aggiungerne altri. Per più righe insieme usa la tastiera. Il lettore non rileva le avvertenze fuori dall’inquadratura. Verifica sempre l’etichetta e le indicazioni locali.

## Compilazione

Servono JDK 17 e Android SDK con la piattaforma API 36, i Build Tools e la variabile `ANDROID_HOME` impostata. Android 8.0 (API 26) è la versione minima supportata. Il progetto usa il wrapper Gradle incluso. La prima compilazione richiede la connessione per ottenere Gradle, gli strumenti e le dipendenze di test.

```sh
cd mobile/android
./gradlew :app:testDebugUnitTest :app:lintRelease :app:assembleRelease
```

Il pacchetto da firmare viene prodotto in `app/build/outputs/apk/release/app-release-unsigned.apk`. Per una prova locale con un emulatore o un dispositivo di sviluppo, eseguire `./gradlew :app:installDebug`.

I test verificano il calendario, il ripristino delle correzioni, gli orari, l’esportazione, la ricerca nella guida e la lettura dell’informativa. Per una verifica manuale, selezionare la sera del 7 gennaio 2027, controllare Sacco PLT e Vetro per il ritiro dell’8 e impostare «Nessun ritiro». Chiudere e riaprire l’app in modalità aereo. La correzione deve rimanere visibile fino al ripristino.

## Privacy e assistenza

L’app non richiede il permesso Internet, non contiene pubblicità e non traccia le consultazioni. Il permesso per le notifiche serve per gli avvisi locali. L’app ascolta il completamento dell’avvio del sistema per riprogrammarli. La fotocamera viene richiesta solo se scegli di usarla. Le immagini sono analizzate in memoria sul dispositivo e non vengono salvate o trasmesse.

Collegamenti, bozze email e file di calendario usano altre app su richiesta dell’utente. «Segnala un errore» nei risultati dell’etichetta prepara una bozza generica senza testo dell’etichetta o immagini. L’invio è facoltativo. La ricerca vocale facoltativa usa il servizio del sistema, che può elaborare l’audio tramite Internet.

[Informativa](https://eco.iteralabs.io/mobile/privacy.html) · [Assistenza](https://eco.iteralabs.io/mobile/support.html) · [Email](mailto:eco@iteralabs.io)

## Fonti e licenze

- [Calendario 2025 del Comune di Mapello](https://www.comune.mapello.bg.it/export/sites/default/.galleries/documenti/Notiziari/Ecocalendario-2025.pdf), [calendario 2026](https://www.sileaspa.it/wp-content/uploads/2025/12/Mapello-ecocalendario26_web.pdf) e [calendario 2027 di Silea](https://www.sileaspa.it/wp-content/uploads/2026/12/Mapello-ecocalendario27_web.pdf). Le date dei ritiri sono in [mapello.json](mobile/shared/mapello.json). Il calendario visualizza la sera precedente nel fuso Europe/Rome. L’aggiornamento delle annualità richiede una nuova versione dell’app.
- [Guida locale](mobile/shared/guide.json) con esempi di conferimento. Per indicazioni aggiornate consultare il [servizio del Comune](https://www.comune.mapello.bg.it/servizi/ambiente-e-territorio/servizio-gestione-e-raccolta-rifiuti/) e [Silea](https://www.sileaspa.it/raccolte-differenziate/calendario-raccolta-rifiuti/).
- [Icona originale](mobile/shared/icon.svg) con foglia e calendario. La [testata](frontend/public/img/mapello.webp) è un’illustrazione stilizzata generata con ImageGen. Le schermate di presentazione sono acquisizioni dell’app su emulatori Android.
- [Riconoscimento degli oggetti e riproduzione dei pesi](mobile/android/model/README.md). Il modello MobileNet V1 0.5/160 di Google è distribuito con [licenza Apache 2.0](mobile/android/app/src/main/assets/MOBILENET_LICENSE.txt). Per il classificatore specializzato sono incluse le [annotazioni](docs/vision/objects.csv) e la [licenza MIT di TrashNet](docs/vision/TrashNet-LICENSE.txt). Il progetto non include le immagini del dataset.
- [Licenza MIT del codice](LICENSE). I riferimenti ai documenti del servizio non costituiscono una licenza sui materiali di terzi. Il [wrapper Gradle](https://github.com/gradle/gradle) è distribuito con [licenza Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0).
