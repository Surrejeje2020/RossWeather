# Brief: app meteo Android personale

Documento da dare a Claude Code come punto di partenza. Non contiene un planning: le fasi si decidono dopo.

## 1. Obiettivo

Una sola app Android, per uso esclusivamente personale, che sostituisce 3-4 app meteo. Deve unire in un posto solo:

- previsioni con **incertezza tra modelli** visibile
- **radar** precipitazioni su mappa
- **widget** per la home

Non verrà pubblicata sul Play Store. Si installa come APK e **si aggiorna dall'app stessa** (vedi sezione 6).

## 2. Vincoli e decisioni già prese

- Android nativo: Kotlin + Jetpack Compose. Widget con Jetpack Glance.
- Nessun backend proprio. Le API si chiamano direttamente dal telefono.
- Cache locale per funzionare anche senza rete (ultimi dati disponibili).
- Uso personale: i termini non commerciali delle API gratuite sono accettabili. Se in futuro l'uso cambia, ricontrollare le licenze.
- Lingua dell'interfaccia: italiano. Unità metriche. Località di partenza: Torino.
- Stile grafico: Ubuntu 26.04 (tema Yaru, accento arancione). Il mockup è fornito a parte.

## 3. Funzioni

### Core
- Meteo attuale: temperatura, percepita, condizione, vento, UV, umidità, pressione, alba e tramonto
- Previsione oraria (48 h) e giornaliera (fino a 14 giorni)
- Più località salvate, ricerca per nome e posizione GPS
- Probabilità e quantità di pioggia per ora

### Incertezza multi-modello (funzione centrale)
- Richiedere più modelli nella stessa chiamata a Open-Meteo (parametro `models`, per esempio ECMWF IFS, ICON, GFS, Météo-France; verificare i nomi attuali nella documentazione).
- Mostrare nei grafici la mediana e una fascia min-max tra i modelli.
- Per ogni giorno, un indicatore di affidabilità (modelli concordi / discordi), derivato dalla dispersione tra modelli.
- Dettaglio per singolo modello al tocco.

### Radar
- Mappa con tile radar sovrapposte, animazione delle ultime ore, nowcast breve se la fonte lo offre.
- Mappa con MapLibre (o osmdroid se più semplice).
- La fonte radar è la parte più instabile: isolarla dietro un'interfaccia (`RadarProvider`) per poterla sostituire. RainViewer ha ridotto il servizio gratuito nel 2025 (zoom massimo limitato, termini per uso personale): verificare lo stato attuale prima di costruirci sopra, e valutare alternative.

### Widget
- Piccolo: temperatura attuale + pioggia imminente.
- Medio: prossime ore con mini-grafico e icone.
- Aggiornamento periodico via WorkManager, dati dalla cache, attenzione alla batteria.

### Notifiche
- Pioggia in arrivo nella località selezionata.
- Riepilogo mattutino opzionale.
- Allerte ufficiali (Protezione Civile, ARPA Piemonte): fonte da individuare, non coperte da Open-Meteo.

### Extra (dopo)
- Qualità dell'aria e pollini (endpoint separato di Open-Meteo)
- Storico e confronto con gli anni passati
- Tema scuro/chiaro, uso offline rifinito

## 4. Fonti dati

| Dato | Fonte | Note |
|---|---|---|
| Previsioni, multi-modello, storico | Open-Meteo | Gratuito per uso non commerciale, nessuna chiave, attribuzione CC BY 4.0, circa 10.000 chiamate al giorno |
| Geocoding | Open-Meteo Geocoding | Basta per la ricerca città |
| Qualità aria | Open-Meteo Air Quality | Endpoint separato |
| Radar | Da verificare (RainViewer o alternativa) | Dietro `RadarProvider` |
| Allerte | Protezione Civile / ARPA | Da individuare |

Mostrare l'attribuzione a Open-Meteo (e al provider radar) nelle impostazioni o nella schermata "Info".

## 5. Architettura

- Pattern: MVVM, repository per ogni fonte, coroutine e Flow.
- Rete: Retrofit/OkHttp (o Ktor) con kotlinx.serialization.
- Persistenza: Room per località e cache previsioni, DataStore per le impostazioni.
- Modulo `weather` con un modello dati unico, indipendente dalla fonte, in modo da poter cambiare fornitore.
- WorkManager per widget, notifiche e controllo aggiornamenti.
- Un solo modulo Gradle all'inizio; separare solo se serve.

## 6. Aggiornamento dall'app (requisito importante)

Dopo la prima installazione manuale dell'APK, l'app deve poter aggiornarsi da sola.

**Distribuzione**
- Ogni versione si pubblica come APK in un posto raggiungibile dall'app. Opzione consigliata: **GitHub Releases** di un repository pubblico (senza segreti nel codice). In alternativa un JSON statico su un proprio hosting. Evitare repository privati: richiederebbero un token dentro l'app.
- Un file `latest.json` (o l'API delle release) con: `versionCode`, `versionName`, URL dell'APK, hash SHA-256, note di rilascio.

**Flusso nell'app**
1. Controllo versione all'avvio e periodico (WorkManager), più un pulsante "Controlla aggiornamenti" nelle impostazioni.
2. Se `versionCode` remoto è maggiore di quello installato, mostrare le note di rilascio e il pulsante "Aggiorna".
3. Download dell'APK (DownloadManager o OkHttp) in una cartella dell'app, con barra di avanzamento.
4. **Verifica dell'hash SHA-256** prima di installare. Se non coincide, annullare.
5. Installazione con `PackageInstaller` (sessione). Su Android 12+ si può richiedere `USER_ACTION_NOT_REQUIRED` per aggiornamenti senza conferma, ma solo se l'app è l'installer di riferimento; altrimenti l'utente conferma una volta.

**Requisiti tecnici**
- Permesso `REQUEST_INSTALL_PACKAGES` e abilitazione manuale di "Installa app sconosciute" per questa app al primo uso (guidare l'utente).
- **Stessa chiave di firma** per tutte le versioni, altrimenti Android rifiuta l'aggiornamento. Conservare il keystore in modo sicuro e fuori dal repository.
- `versionCode` sempre crescente.
- Gestire errori: rete assente, spazio insufficiente, download interrotto (riprendere o ripetere), installazione annullata.
- Pulire gli APK scaricati dopo l'installazione.

**Per Claude Code**: configurare anche uno script o una GitHub Action che costruisce l'APK firmato, genera l'hash, aggiorna `latest.json` e crea la release.

## 7. Schermate

1. **Home**: meteo attuale, ore, giorni, indicatore di affidabilità
2. **Incertezza**: grafici con fascia tra modelli, dettaglio per modello
3. **Radar**: mappa con animazione
4. **Località**: elenco, aggiunta, ordinamento
5. **Dettaglio giorno**
6. **Impostazioni**: unità, notifiche, widget, aggiornamenti, info e attribuzioni

## 8. Interfaccia (stile Ubuntu 26.04)

- Tema Yaru: accento arancione Ubuntu (`#E95420`), superfici aubergine scuro o grigio chiaro, angoli arrotondati moderati.
- Font Ubuntu Sans (o Ubuntu) se la licenza lo permette, altrimenti un sostituto simile.
- Barra superiore stile GNOME, icone lineari semplici.
- Tema scuro e chiaro.
- Il file di mockup allegato è il riferimento visivo.

## 9. Criteri di accettazione

- La home carica da cache in meno di un secondo e si aggiorna in background.
- I grafici mostrano la fascia tra modelli e il dettaglio per modello.
- Il widget si aggiorna senza consumare batteria in modo evidente.
- Il radar degrada in modo pulito se la fonte non risponde (messaggio, non crash).
- L'aggiornamento dall'app funziona da una versione all'altra con verifica dell'hash.
- Funziona senza rete mostrando gli ultimi dati con l'orario dell'ultimo aggiornamento.

## 10. Rischi da verificare subito

- Disponibilità e termini della fonte radar.
- Fonte e formato delle allerte italiane.
- Consumo batteria di widget e notifiche.
- Gestione sicura del keystore di firma.
