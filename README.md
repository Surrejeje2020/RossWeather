# RossWeather

App meteo Android personale: previsioni con incertezza tra modelli, radar e widget in un'unica app.
Requisiti completi in [`docs/BRIEF.md`](docs/BRIEF.md), riferimento grafico in [`docs/mockup/`](docs/mockup/).

<img src="docs/screenshots/oggi.png" alt="Schermata Oggi" width="300"> <img src="docs/screenshots/localita.png" alt="Schermata Località" width="300"> <img src="docs/screenshots/modelli.png" alt="Schermata Modelli" width="300">

## Stato

| Parte | Stato |
|---|---|
| Struttura progetto (Kotlin, Compose, MVVM, Room, DataStore, Retrofit) | fatto |
| Schermata **Oggi** con dati reali Open-Meteo, cache offline, affidabilità tra modelli | fatto |
| Navigazione in basso (Oggi, Modelli, Radar, Altro) | fatto; Altro contiene unità, notifiche, widget, aggiornamenti e attribuzioni |
| Località: ricerca per nome, posizione GPS, elenco con ordinamento ed eliminazione | fatto, da provare su telefono |
| Confronto modelli: mediana e fascia min-max, dettaglio per modello al tocco, divergenze | fatto, da provare su telefono |
| Radar: mappa MapLibre, animazione delle ultime 2 ore, Protezione Civile con RainViewer di riserva | fatto, da provare su telefono |
| Aggiornamento dall'app (GitHub Releases, SHA-256, PackageInstaller) e GitHub Action di rilascio | fatto, prima release da pubblicare |
| Widget Home: Meteo attuale, Affidabilità oggi, Prossime ore (Glance) | fatto, da provare su telefono |
| Tema chiaro e scuro che segue il telefono (app e widget); testi dell'app in inglese | fatto, da provare su telefono |
| Notifiche: pioggia in arrivo, riepilogo mattutino, allerte della Protezione Civile (con card in Oggi) | fatto, da provare su telefono |
| Widget orologio meteo: Classico, Analogico, Pannello, con foto per ogni condizione | fatto, da provare su telefono |
| Unità di misura (°C/°F, km/h, m/s, mph, nodi, mm/pollici) | fatto, da provare su telefono |
| Dettaglio giorno: ore, pioggia, vento, alba e tramonto, affidabilità | fatto, da provare su telefono |
| Effetti animati nei widget orologio (6 fotogrammi, disattivabili) | fatto, da provare su telefono |
| Qualità dell'aria e pollini (Open-Meteo Air Quality, CAMS) in Oggi e nel dettaglio giorno | fatto, da provare su telefono |
| Storico e clima: normali 1991–2020, record, mese in corso e confronto con gli anni passati (ERA5) | fatto, provato su telefono |
| Livelli dei fiumi in Piemonte (Arpa Piemonte) con soglie e notifica al superamento | fatto, da provare su telefono |
| Misure vere della stazione Arpa più vicina in Oggi (Piemonte): temperatura, pioggia, vento, umidità | fatto, da provare su telefono |

## Struttura

```
app/src/main/java/com/rossweather/
  weather/        modello dati unico, indipendente dalla fonte; affidabilità; codici WMO
  data/remote/    Open-Meteo: API Retrofit e parser JSON
  data/local/     Room (località, cache previsioni) e DataStore (impostazioni)
  data/           repository: la UI osserva la cache, refresh() scarica e aggiorna
  ui/theme/       token Yaru (dal mockup), font Ubuntu Sans, icone lineari
  ui/today/       schermata Oggi: presenter (logica pura, testata), ViewModel, Compose
  ui/day/         dettaglio giorno: presenter, ViewModel, Compose
  ui/air/         qualità dell'aria e pollini: presenter e schede
  ui/climate/     storico e clima: presenter, schermata Climate, schede
  rivers/         livelli dei fiumi di Arpa Piemonte: modello, parser, repository
  observations/   misure delle stazioni meteo di Arpa Piemonte: scelta stazione, parser, repository
  ui/observations/ riga e scheda delle misure in Oggi
  ui/rivers/      fiumi: presenter, scheda in Oggi, schermata River levels
  ui/more/        schermata Altro: unità, notifiche, widget, aggiornamenti
  weather/radar/  interfaccia RadarProvider, fallback, palette comune dei tile
  data/radar/     provider Radar-DPC e RainViewer, ricolorazione dei tile per MapLibre
  ui/radar/       schermata Radar: mappa, animazione, legenda
  ui/nav/         barra in basso e navigazione
  alerts/         allerte DPC: parser CAP, zone di allerta, testi
  notify/         notifiche: pioggia, riepilogo, allerte (WorkManager)
```

## Dati

Due chiamate parallele a Open-Meteo a ogni aggiornamento:

1. **best match**: meteo attuale, 14 giorni, orario, probabilità di pioggia, `minutely_15` per le prossime 2 ore;
2. **multi-modello** (`models=ecmwf_ifs,icon_seamless,gfs_seamless,meteofrance_seamless`): temperatura e pioggia per modello.

I nomi dei modelli sono in `WeatherModel` (verificati sull'API il 18/12/2026). Météo-France arriva a circa 4 giorni, ICON a circa 7; oltre restano ECMWF e GFS.

**Affidabilità del giorno**: media tra l'intervallo delle massime e quello delle minime dei modelli. Alta fino a 2,5 °C (con almeno 3 modelli), media fino a 4,5 °C, poi bassa. Soglie empiriche, in `Reliability.kt`.

La cache è il JSON del modello dati unico in Room: la schermata parte subito dagli ultimi dati e si aggiorna in background se hanno più di 15 minuti. Senza rete mostra i dati salvati con l'orario.

## Qualità dell'aria e pollini

Terza chiamata, in parallelo alle due delle previsioni, al servizio Air Quality di Open-Meteo (`air-quality-api.open-meteo.com`, dati CAMS di Copernicus): indice europeo (EAQI) con i sotto-indici, PM2.5, PM10, NO₂, ozono e sei pollini (graminacee, betulla, ontano, olivo, artemisia, ambrosia), ora per ora per circa 4–5 giorni (i pollini circa 3, solo in Europa).

- Si riscarica al massimo una volta l'ora (i dati sono orari) e finisce nella stessa cache delle previsioni. Se il servizio non risponde, le previsioni si aggiornano lo stesso e resta l'ultimo dato sull'aria; oltre 6 ore la scheda sparisce invece di mostrare un valore vecchio.
- **Oggi**: indice dell'ora in corso con livello e colore della scala europea (0–20 good, 20–40 fair, 40–60 moderate, 60–80 poor, 80–100 very poor, oltre extremely poor), inquinante principale (il sotto-indice più alto), da che ora peggiora nel resto della giornata, striscia delle prossime 24 ore, valori attuali in µg/m³.
- **Pollini**: picco della giornata per tipo, solo quelli presenti, con le soglie del National Allergy Bureau (granuli/m³): alberi 1–14 basso, 15–89 moderato, da 90 alto; graminacee 1–4, 5–19, da 20; artemisia e ambrosia 1–9, 10–49, da 50. Sotto 1 granulo/m³ non si mostrano. Fuori dall'Europa la scheda dice che la previsione dei pollini non c'è.
- **Dettaglio giorno**: indice peggiore della giornata, a che ora e per quale inquinante, e pollini; solo per i giorni coperti per almeno 12 ore.
- Logica in `AirPresenter.kt`, con test su una risposta reale di Torino (`torino_air.json`).

## Storico e clima

Archivio giornaliero ERA5 (rianalisi di Copernicus) dal servizio Historical Weather di Open-Meteo (`archive-api.open-meteo.com`, modello `era5`): massima, minima e pioggia per ogni giorno dal 1991 alla fine dell'anno scorso.

- **Perché dal 1991 e non dal 1940**: Open-Meteo conta le richieste a peso (circa una chiamata ogni 14 giorni di dati richiesti), con un limite di 10.000 al giorno per indirizzo IP. L'archivio completo dal 1940 costerebbe più di 2.000 chiamate per località; dal 1991 ne bastano un migliaio, una volta sola. Di conseguenza i record sono "dal 1991".
- **Perché ERA5 e non ERA5-Land**: su Torino ERA5-Land risulta circa 2° più freddo e non dà la pioggia; ERA5 (celle di circa 25 km) torna con le medie note (20 dicembre 7,3° / 0,8°, 15 luglio 29,1° / 19,1°, circa 950 mm l'anno). In collina o in montagna può comunque scostarsi di un grado o due dalle stazioni.
- **Normali**: per ogni giorno dell'anno, media di massime e minime 1991–2020 su una finestra di ±7 giorni (30 anni × 15 giorni), più il 10° e il 90° percentile della massima: fuori da quella fascia il giorno è "insolito". Il 29 febbraio usa il 28. Servono almeno 20 anni di dati.
- **Giorni recenti**: l'archivio ERA5 arriva con qualche giorno di ritardo, quindi il mese in corso viene dalla chiamata delle previsioni con `past_days=31` (ripresa al massimo ogni 6 ore).
- **Salvataggio**: un file JSON per località in `files/climate/` (circa 400 KB), scaricato solo dall'app in primo piano, mai dai widget o in background. A gennaio si aggiunge solo l'anno appena finito; se "La mia posizione" si sposta di oltre ~15 km si riscarica tutto. Rimuovendo una località si cancella il suo file. Senza rete resta quello che c'è.
- **Oggi**: riga sotto la temperatura ("2° above normal for 20 December", "Unusually warm…" oltre il 90° percentile) e scheda **Climate** con il riepilogo del mese, che apre la schermata dedicata.
- **Schermata Climate**: grafico del mese con la fascia 10°–90° percentile, la normale tratteggiata, le massime osservate e quelle previste; riepilogo del mese fin qui (scarto dalla normale, pioggia rispetto alla media, posizione tra gli stessi giorni degli anni dal 1991); tabella con gli ultimi 10 anni.
- **Dettaglio giorno**: normale del giorno, scarto della massima prevista, record (massima più alta e minima più bassa di quella data).
- Se il download non riesce, in Oggi la scheda Climate resta visibile con "Tap to try again".
- Logica in `Climate.kt` e `ClimatePresenter.kt`, con test sull'archivio reale di Torino (`torino_archive_1991_2025.json.gz`).

## Misure delle stazioni (Piemonte)

Accanto alla previsione, in Oggi, i valori misurati dalla rete meteo di Arpa Piemonte. Come i fiumi, solo per le località in Piemonte (zone di allerta `Piem-…`).

- **Stazioni**: elenco incluso nell'app (`assets/weather_stations.json`, 301 stazioni con nome, quota e sensori), generato con `scripts/arpa_stations.py` insieme a quello degli idrometri.
- **Scelta**: per ogni grandezza la stazione più vicina entro 12 km che abbia quel sensore e una quota entro 250 m da quella della località (la quota arriva da Open-Meteo, campo `elevation`): in Piemonte la stazione più vicina può stare 1000 m più in alto. L'umidità viene dalla stessa stazione della temperatura quando c'è. Per il centro di Torino: temperatura, umidità e pioggia da Giardini Reali, vento da Via della Consolata (Giardini Reali non ha l'anemometro); la scheda dice da dove arrivano pioggia e vento quando la stazione è diversa.
- **Dati**: `rischi_naturali/data/tr/<grandezza>/<id>.geojson`, serie orarie degli ultimi 7 giorni, orari UTC. Grandezze: `terma` (temperatura), `igro` (umidità), `pluv_hh` (pioggia oraria in mm: il file `pluv` è solo il campione di 10 minuti e sommato darebbe meno pioggia), `velv` o, dove manca, `vels` (vento medio, m/s), `velr` (raffica), `dirv` (direzione). Si scaricano in parallelo al massimo ogni 20 minuti, solo dall'app in primo piano; l'ultima risposta resta in `files/observations/`.
- **Oggi**: sotto la temperatura prevista la riga "Measured now: 7.6° at Torino Giardini Reali"; sotto, la scheda con temperatura, minima e massima misurate da mezzanotte, umidità, pioggia dell'ultima ora, di oggi e delle ultime 24 ore, vento con direzione e raffica. Temperatura con un decimale (qui la precisione è vera); unità secondo le impostazioni.
- Una misura più vecchia di 3 ore non si mostra; se non resta nulla di recente la scheda sparisce. La pioggia sommata richiede almeno l'80% delle ore.
- Logica in `observations/Observations.kt` e `ui/observations/ObservationsPresenter.kt`, con test su risposte reali di Giardini Reali e Via della Consolata (`arpa_obs/`).

## Livelli dei fiumi (Piemonte)

Dati della rete idrometrica di Arpa Piemonte, gli stessi delle pagine "Dettaglio stazione" del sito (per esempio Torino Murazzi Po). Compaiono solo se la località è in Piemonte.

- **Quando compaiono**: la località deve cadere in una zona di allerta piemontese (codici `Piem-…` delle zone già incluse per le allerte). Si mostrano le stazioni entro 15 km, al massimo 3, dalla più vicina; se non ce n'è nessuna, la più vicina entro 30 km.
- **Stazioni**: elenco incluso nell'app (`assets/river_stations.json`, 115 idrometri), generato con `scripts/arpa_stations.py` da `rischi_naturali/data/tr/sensors.geojson`. Si rigenera a mano quando Arpa cambia la rete.
- **Dati**: per ogni stazione `rischi_naturali/data/tr/idro/<id>.geojson` (circa 18 KB): livello orario degli ultimi 7 giorni in metri sopra lo zero idrometrico, orari in UTC, e le tre soglie ufficiali: presoglia (pre-alert), soglia di guardia (warning, piena ordinaria) e soglia di pericolo (danger, piena straordinaria). Alcune stazioni non hanno tutte le soglie; i valori marcati come mancanti (`MMM`) si scartano. Si riscarica al massimo ogni 20 minuti; l'ultima risposta resta in `files/rivers/`.
- **Stato e tendenza**: lo stato viene dall'ultima misura confrontata con le soglie. Il segnale oscilla di circa ±10 cm da un'ora all'altra, quindi la tendenza confronta la media delle ultime 6 ore con quella delle 6 precedenti: sale o scende se la differenza supera 10 cm. Una stazione senza misure da più di 6 ore risulta ferma ("No data since…") e non fa scattare notifiche.
- **Oggi**: scheda "River levels" con fiume, località e distanza, livello attuale con freccia della tendenza, andamento delle ultime 24 ore e stato colorato (verde, giallo, arancione, rosso). Se una stazione supera una soglia la scheda sale in cima, sotto le allerte.
- **Schermata River levels**: per ogni stazione grafico dei 7 giorni con le linee delle soglie, distanza dalla soglia successiva, soglie.
- **Notifiche**: in Altro → Notifications, interruttore "River levels" con soglia minima (pre-alert, warning, danger; predefinita warning). Ogni ora, con rete e solo se la località è in Piemonte, si controllano le stazioni vicine: una notifica per stazione, livello e giorno, e una nuova se il fiume sale alla soglia successiva.
- Logica in `rivers/Rivers.kt` e `ui/rivers/RiversPresenter.kt`, con test su una risposta reale dei Murazzi (`arpa_torino_murazzi.json`).

## Modelli

Temperatura, pioggia o vento, nelle prossime 48 ore (orario) o nei prossimi 14 giorni (giornaliero: massima, somma della pioggia, raffica massima del vento orario). La linea è la mediana, la fascia va dal minimo al massimo dei modelli e compare solo dove ce ne sono almeno due: a 14 giorni si restringe quando Météo-France e poi ICON finiscono.

- Tocco o trascinamento sul grafico: valori di ogni modello in quell'istante; la tabella passa a quel giorno.
- Tocco su una riga della tabella: la linea di quel modello viene evidenziata (bianca col tema scuro, scura col tema chiaro).
- **Dove i modelli divergono**: per temperatura e vento cerca il modello che si discosta dalla mediana degli altri (soglie 3 °C e 15 km/h, per almeno 3 ore di fila) e dice da quando; per la pioggia confronta i totali del periodo, solo tra i modelli che coprono almeno l'80% della finestra. Logica in `ModelsPresenter.kt`, con test sui dati reali.
- La card Affidabilità nella schermata Oggi apre questa schermata, e così "Compare models" nel dettaglio di un giorno, già posizionata su quel giorno.

## Dettaglio giorno

Si apre toccando un giorno nella lista dei 14 giorni in Oggi; le frecce in alto passano al giorno prima o dopo.

- In alto: massima, minima, condizione, pioggia del giorno con la probabilità massima.
- Affidabilità del giorno, con la forbice delle massime tra i modelli; il tocco apre Modelli su quel giorno.
- Ora per ora (oggi dall'ora in corso, gli altri giorni tutte le 24 ore): icona, temperatura, probabilità di pioggia con barra, quantità se almeno 0,1 mm, vento.
- Dettagli: alba, tramonto, durata del giorno, UV massimo, vento massimo, ore con pioggia probabile (almeno 50%).
- Tutto viene dalla cache, come Oggi: niente chiamate in più. Logica in `DayPresenter.kt`, con test sui dati reali.

## Località

- Ricerca con Open-Meteo Geocoding: due richieste in parallelo, una limitata all'Italia e una globale, con i risultati italiani in cima (la sola ricerca globale per "Bra" non trova la Bra piemontese).
- "Usa la mia posizione" chiede solo la posizione approssimata (permesso COARSE) e usa LocationManager e Geocoder di sistema, senza Google Play Services. La località "La mia posizione" va in cima all'elenco e a ogni aggiornamento del meteo riprende le coordinate; nome e database cambiano solo se ci si è spostati di più di 1 km.
- Elenco: tocco per selezionare, frecce per ordinare, cestino per eliminare (l'ultima località non si elimina). Si apre dal menu della località in Oggi, voce "Gestisci località".

## Radar

Dettagli e verifiche delle fonti in [`docs/radar-fonti.md`](docs/radar-fonti.md).

- Fonte principale: **Radar-DPC** (Protezione Civile), intensità di pioggia al suolo, 13 fotogrammi ogni 10 minuti sulle ultime 2 ore. Se l'ultimo istante annunciato non è ancora disegnato, si torna indietro di 5 minuti alla volta.
- Riserva: **RainViewer** (zoom massimo 7, poi la mappa ingrandisce i tile). Se nessuna delle due risponde, la mappa resta visibile con un messaggio e il pulsante "Riprova".
- I tile delle due fonti vengono ricolorati sulla stessa scala del mockup (Debole, Moderata, Forte) da un interceptor del client HTTP di MapLibre. Le soglie della DPC sono ricavate dai colori, quindi approssimate.
- Mappa di base: stile scuro di [OpenFreeMap](https://openfreemap.org/) (gratuito, senza chiave).
- La scritta "Arriva in ~N min" viene dalla previsione Open-Meteo a 15 minuti: nessuna fonte radar gratuita offre più dati futuri.

Prova dal vivo delle fonti (scrive i tile originali e ricolorati in `app/build/radar-live/`):

```
RADAR_LIVE=1 ./gradlew :app:testDebugUnitTest --tests '*RadarLiveTest*'
```

## Build

Serve JDK 17+ e l'Android SDK (compileSdk 37.2).

```
./gradlew :app:testDebugUnitTest   # test
./gradlew :app:assembleDebug       # APK in app/build/outputs/apk/debug/
scripts/release.sh                 # APK firmato + latest.json in dist/ (serve il keystore)
```

## Notifiche

Si accendono e spengono in **More → Notifications** (su Android 13+ l'app chiede il permesso una volta al primo avvio; se negato, "Turn on" porta alle impostazioni di sistema). Valgono per la località selezionata. Tre canali separati, regolabili anche dalle impostazioni di Android.

- **Rain on the way** (attiva di default): ogni 30 minuti `RainWorker` aggiorna i dati a 15 minuti e notifica se adesso è asciutto e la pioggia arriva entro un'ora ("Light rain in about 30 min"). Al massimo una ogni 3 ore, niente dalle 23 alle 7 (ora del telefono), niente se i dati hanno più di 45 minuti. Logica in `RainCheck.kt`.
- **Morning summary** (spenta di default, ora a scelta, 07:30): minima e massima, cielo, da che ora piove, affidabilità ed eventuale allerta. Una volta al giorno; se il telefono la ritarda di oltre 3 ore si salta. Logica in `MorningSummary.kt`.
- **Official alerts** (attiva di default, soglia gialla o arancione): Bollettino di criticità nazionale della Protezione Civile (rischio idrogeologico, idraulico, temporali; oggi e domani). Comprende le valutazioni delle Regioni, quindi anche di ARPA Piemonte. Fuori dall'Italia non ci sono allerte.
  - `AlertsWorker` ogni 3 ore chiede all'API di GitHub l'ultimo commit di [pcm-dpc/DPC-Bollettini-Criticita-Idrogeologica-Idraulica](https://github.com/pcm-dpc/DPC-Bollettini-Criticita-Idrogeologica-Idraulica) che tocca `files/xml`; se è nuovo scarica lo zip del giorno (circa 5 KB) e legge il file CAP. Niente token: l'API pubblica concede 60 richieste l'ora.
  - Le zone di allerta (187) sono incluse nell'app, semplificate a ~400 m: `app/src/main/assets/alert_zones.json`, generato da `scripts/alert_zones.py` (mappa topojson del bollettino più i codici zona ricavati dai CAP). Se le zone cambiano, si rigenera.
  - Una notifica per giorno, ripetuta solo se compare un rischio o un livello nuovo. La schermata Oggi mostra le allerte in una card.
- In background si scarica solo la previsione principale; il confronto tra modelli si riscarica ogni 6 ore o quando si apre l'app.

## Tema e lingua

- L'app segue il tema del telefono: chiaro di giorno, scuro di notte se il telefono è impostato così. Le due palette Yaru sono in `ui/theme/Theme.kt` (`YaruDark` dal mockup, `YaruLight` con lo stesso arancio; per il testo arancio su fondo chiaro si usa una tonalità più scura, leggibile).
- Il fondo della finestra all'avvio viene da `res/values/themes.xml` e `res/values-night/themes.xml`; le barre di sistema si adattano da sole.
- La mappa del radar resta scura in entrambi i temi: i colori della pioggia si leggono meglio su fondo scuro.
- I widget usano coppie di colori giorno/notte (`Widgets.kt`, `res/values*/widget_colors.xml`).
- Tutti i testi dell'app (schermate, widget, notifiche, errori, note di rilascio) sono in inglese; README e commenti nel codice restano in italiano.

## Unità di misura

In Altro → Units: temperatura (°C, °F), vento (km/h, m/s, mph, nodi), pioggia (mm, pollici). Valgono per schermate, widget e notifiche.

- Open-Meteo, la cache e tutti i calcoli (affidabilità, soglie di pioggia, divergenze) restano in °C, km/h e mm: si converte solo quando un valore viene mostrato (`weather/Units.kt`, funzioni in `ui/common/Format.kt`). Cambiare unità non richiede un nuovo download.
- Le differenze di temperatura ("entro ±1,5°") si convertono senza lo spostamento di 32°: in °F diventano ±2,7°.
- Nel grafico dei Modelli le serie e le soglie di discordanza si convertono insieme; le tacche dell'asse restano tonde anche con i pollici (passi da 0,01 in su).
- La pioggia ha un decimale in mm e due in pollici.

## Widget

Tre widget (Jetpack Glance), come nel mockup: **Meteo attuale** 2×2 (temperatura, condizione, pioggia imminente), **Affidabilità oggi** 2×2 (il tocco apre Modelli) e **Prossime ore** 4×2 (ora, icona, temperatura, barra della probabilità di pioggia; il numero di ore segue la larghezza, le icone spariscono se il widget è basso).

- Mostrano la località selezionata nell'app e leggono solo la cache: senza rete resta l'ultimo dato, con l'orario se ha più di 2 ore. Se la cache ha più di un'ora, la temperatura viene dalla previsione oraria dell'ora in corso invece che dalle condizioni del download.
- `WidgetRefreshWorker` (WorkManager, ogni 30 minuti, solo se c'è almeno un widget) scarica dati nuovi se quelli in cache hanno più di 25 minuti, poi ridisegna i widget. In background non chiede la posizione: usa l'ultima salvata.
- Quando l'app scarica dati o cambia località, i widget si aggiornano subito.
- Le icone dei widget sono vector drawable (`res/drawable/ic_w_*.xml`) con gli stessi tracciati di `AppIcons`.
- Logica in `WidgetPresenter.kt` (test sui dati reali); il contenuto dei widget è verificato con `glance-appwidget-testing`. L'aspetto non si può renderizzare qui: va controllato sul telefono.

## Widget orologio

Tre widget separati, ognuno con il suo provider e senza schermata di configurazione: **Orologio · Classico** (ora grande, data, meteo in basso), **Orologio · Analogico** (quadrante con numeri e tacche sulla foto) e **Orologio · Pannello** (ora, data e pannello vetro con meteo e prossime 3 fasce orarie). Base 2×2, ridimensionabili.

- Sono `RemoteViews` classici (`widget/clock/ClockWidgets.kt`), non Glance: servono `TextClock` e `AnalogClock`, che il launcher fa avanzare da solo senza aggiornamenti dall'app.
- L'ora è nel formato 24 ore; la data (`EEEE d MMMM`) segue la lingua del telefono, quindi su un telefono in italiano si legge "sabato 19 dicembre". Il resto del widget è in inglese come l'app.
- Lo sfondo è una foto scelta dal codice meteo WMO (stesse icone di `WeatherCodes`), con un velo scuro di intensità diversa per foto e stile:

| Codici WMO | Sfondo | Velo (digitale / analogico) |
|---|---|---|
| 0–1 di giorno | `bg_clear_day` (spiaggia) | 0,45 / 0,34 |
| 0–1 di notte (tra tramonto e alba) | `bg_clear_night` (Via Lattea) | 0,25 / 0,22 |
| 2–3, 45, 48 e codici non previsti | `bg_cloudy` (lago nella nebbia) | 0,38 / 0,34 |
| 51–67, 80–82 | `bg_rain` (strada bagnata) | 0,38 / 0,30 |
| 95–99 | `bg_thunderstorm` (fulmini) | 0,32 / 0,28 |
| 71–77, 85–86 | `bg_snow` (montagne innevate) | 0,40 / 0,28 |

- Gli effetti (pioggia, neve, nuvole, sole, stelle, temporale) sono animati a fotogrammi: 6 vector drawable per effetto (`fx_<nome>_0..5`) in un `ViewFlipper`, che il launcher fa girare da solo senza aggiornamenti dall'app e solo mentre la finestra del launcher è visibile (con lo schermo spento o un'app aperta si ferma). Il ciclo si richiude senza salti: la pioggia scende di un'altezza intera a giro, la neve di mezza; stelle, nuvole e sole cambiano piano.
- Passo per fotogramma: pioggia e temporale 160 ms, neve 350, sole 500, stelle 700, nuvole 900. Nel temporale lampo e saetta restano fermi: un lampo a ogni giro (circa un secondo) sarebbe troppo.
- Altro → Widgets → "Animated clock widgets" spegne l'animazione: tutti i fotogrammi diventano il primo e il giro passa a un'ora. Un widget animato occupa un po' più di memoria nel launcher (fino a 6 immagini della dimensione del widget).
- **Lancetta dei secondi**: c'è solo da Android 12 (API 31, `layout-v31/clock_analog.xml`), perché prima `AnalogClock` non la supporta nei widget. Il passo lo decide il sistema (`config_defaultAnalogClockSecondsHandFps`, di solito 1 scatto al secondo) e l'app non lo può cambiare: un movimento continuo vero non è possibile in un widget. La lancetta si ferma quando il widget non è visibile. Sotto Android 12 il quadrante ha solo ore e minuti.
- Dati e aggiornamento come gli altri widget: località selezionata, solo cache, `WidgetRefreshWorker` ogni 30 minuti; se i dati hanno più di 2 ore compare l'orario dell'ultimo download.
- Le dimensioni dei testi seguono la grandezza del widget (scala tra 0,45 e 1,3 del disegno da 280 dp); sotto ~240 dp la riga del Classico usa la forma compatta "Clear · 3° / 11°".
- Quadrante, lancette, effetti e icone sono generati da `scripts/clock_widget_drawables.py` (richiede `fonttools`): i numeri del quadrante sono i tracciati del font Ubuntu Sans Light. Logica dei dati in `ClockPresenter.kt`, con test.

## Aggiornamento dall'app

Solo la versione firmata (`release`, pacchetto `com.rossweather`) si aggiorna da sola; l'APK di prova (`com.rossweather.debug`) no.

- L'app legge `https://github.com/surrejeje2020/rossweather/releases/latest/download/latest.json`: all'avvio (se l'ultimo controllo ha più di 6 ore) e una volta al giorno con WorkManager, solo con rete. Con una versione nuova compaiono un pallino su Altro, un avviso in Oggi e, se permesso, una notifica (una per versione).
- **Altro → Aggiornamenti**: note di rilascio, pulsante Aggiorna, barra di avanzamento, Annulla.
- Download con OkHttp nella cartella privata dell'app (`noBackupFilesDir/updates`). Se si interrompe, riprende da dove era arrivato (Range) e riprova fino a 3 volte. Lo spazio si controlla prima con StorageManager.
- Prima di installare: **SHA-256** uguale a quello di latest.json (altrimenti il file viene eliminato), stesso pacchetto, versionCode atteso e **stessa chiave di firma** dell'app installata.
- Installazione con una sessione di `PackageInstaller`. La prima volta Android chiede di consentire "Installa app sconosciute" per RossWeather: l'app apre la schermata giusta e riprende quando si torna indietro. Su Android 12+ è richiesto `USER_ACTION_NOT_REQUIRED`, che il sistema applica solo quando RossWeather è già l'installer di riferimento, cioè dal secondo aggiornamento fatto dall'app.
- Gli APK già installati vengono cancellati al successivo avvio.

### Pubblicare una versione

1. Aumentare `versionCode` e `versionName` in `app/build.gradle.kts`.
2. Scrivere le note in `note-di-rilascio/<versionName>.md` (finiscono nell'app e nella release).
3. Fare push di un tag `v<versionName>`, per esempio `v0.4.0`, oppure creare la release dal sito di GitHub (Releases → Draft a new release) con un tag nuovo `v<versionName>` e come destinazione il branch che contiene il codice. Nel secondo caso l'Action aggiunge i file alla release appena pubblicata.

   Attenzione: un tag nuovo creato dal sito punta all'ultimo commit del branch scelto, non a un commit a piacere. Per pubblicare una versione più vecchia dell'ultima serve un tag creato apposta su quel commit; altrimenti il controllo tra tag e versionName ferma la build (è successo con la 0.10.0, poi saltata: la 0.11.0 la comprende).

La GitHub Action `.github/workflows/release.yml` esegue i test, lancia `scripts/release.sh` (APK firmato, verifica con apksigner, SHA-256, `latest.json`) e crea la release (o completa quella pubblicata dal sito) con APK, `.sha256` e `latest.json`. Lo script si ferma se il tag non corrisponde a versionName, se mancano le note, se l'APK non è firmato o se versionCode non supera quello già pubblicato.

Una release creata dal sito avvia due corse dell'Action (evento della release e push del tag). Compila solo la prima: la seconda trova già `latest.json` nella release e si ferma. Due build danno APK con byte diversi, e fino alla 0.9.0 la seconda sostituiva i file già annunciati, così le app che avevano letto il primo `latest.json` rifiutavano il download per hash diverso. Dalla 0.9.1, inoltre, l'app rilegge `latest.json` subito prima di scaricare.

**Firma.** Il keystore di release non è nel repository. L'Action lo prende da due segreti del repository (Settings → Secrets and variables → Actions): `ROSSWEATHER_KEYSTORE_BASE64` (il file `.jks` in base64) e `ROSSWEATHER_KEYSTORE_PASSWORD`. Alias `rossweather`. Impronta SHA-256 del certificato: `e7:6a:8e:56:47:0b:82:9a:c6:a4:8d:f5:ac:32:8c:20:86:62:4f:b0:0c:71:c8:27:8e:3e:34:46:19:6c:8b:04`. Se il keystore si perde, le versioni future non potranno aggiornare quella installata (servirà disinstallare e reinstallare).

In locale si può usare lo stesso script con un file `keystore.properties` (ignorato da git) nella radice:

```
storeFile=/percorso/rossweather-release.jks
storePassword=...
keyAlias=rossweather
```

## Licenze e attribuzioni

- Dati meteo: [Open-Meteo](https://open-meteo.com/), CC BY 4.0, uso non commerciale.
- Qualità dell'aria e pollini: Open-Meteo con dati Copernicus Atmosphere Monitoring Service (CAMS).
- Storico e clima: Open-Meteo con dati ERA5 del Copernicus Climate Change Service (C3S).
- Misure delle stazioni e livelli dei fiumi: Arpa Piemonte, rete meteo-idrografica regionale (dati in tempo reale, non validati).
- Radar: Radar-DPC – Dipartimento della Protezione Civile, CC BY-SA; RainViewer per uso personale.
- Allerte: Dipartimento della Protezione Civile, Bollettino di criticità nazionale, CC BY 4.0.
- Mappa: OpenFreeMap, © OpenMapTiles, dati © OpenStreetMap contributors.
- Foto del widget orologio: [Pexels](https://www.pexels.com/license/), licenza Pexels. Spiaggia: [Asad Photo Maldives](https://www.pexels.com/photo/stunning-tropical-beach-with-turquoise-waters-28408486/); Via Lattea: [Mengliu Di](https://www.pexels.com/photo/milky-way-over-mountains-at-night-3213577/); lago nella nebbia: [foto 17170040](https://www.pexels.com/photo/lake-with-fog-17170040/) (autore non indicato nei crediti ricevuti); pioggia: [Marcus Lenk](https://www.pexels.com/photo/city-street-in-rain-5721946/); temporale: [Ahmet Yuksek](https://www.pexels.com/photo/thunderstorm-over-hills-18015078/); neve: [eberhard grossgasteiger](https://www.pexels.com/photo/mountain-beside-body-of-water-708921/). Ritagli quadrati 640×640.
- Font Ubuntu Sans: Ubuntu Font Licence 1.0, testo in [`licenses/`](licenses/UBUNTU-FONT-LICENCE.txt).
