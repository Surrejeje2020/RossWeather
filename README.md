# RossWeather

App meteo Android personale: previsioni con incertezza tra modelli, radar e widget in un'unica app.
Requisiti completi in [`docs/BRIEF.md`](docs/BRIEF.md), riferimento grafico in [`docs/mockup/`](docs/mockup/).

<img src="docs/screenshots/oggi.png" alt="Schermata Oggi" width="300"> <img src="docs/screenshots/localita.png" alt="Schermata Località" width="300"> <img src="docs/screenshots/modelli.png" alt="Schermata Modelli" width="300">

## Stato

| Parte | Stato |
|---|---|
| Struttura progetto (Kotlin, Compose, MVVM, Room, DataStore, Retrofit) | fatto |
| Schermata **Oggi** con dati reali Open-Meteo, cache offline, affidabilità tra modelli | fatto |
| Navigazione in basso (Oggi, Modelli, Radar, Altro) | fatto; Altro mostra per ora solo attribuzioni e versione |
| Località: ricerca per nome, posizione GPS, elenco con ordinamento ed eliminazione | fatto, da provare su telefono |
| Confronto modelli: mediana e fascia min-max, dettaglio per modello al tocco, divergenze | fatto, da provare su telefono |
| Radar: mappa MapLibre, animazione delle ultime 2 ore, Protezione Civile con RainViewer di riserva | fatto, da provare su telefono |
| Widget, notifiche, aggiornamento dall'app | da fare |

## Struttura

```
app/src/main/java/com/rossweather/
  weather/        modello dati unico, indipendente dalla fonte; affidabilità; codici WMO
  data/remote/    Open-Meteo: API Retrofit e parser JSON
  data/local/     Room (località, cache previsioni) e DataStore (impostazioni)
  data/           repository: la UI osserva la cache, refresh() scarica e aggiorna
  ui/theme/       token Yaru (dal mockup), font Ubuntu Sans, icone lineari
  ui/today/       schermata Oggi: presenter (logica pura, testata), ViewModel, Compose
  weather/radar/  interfaccia RadarProvider, fallback, palette comune dei tile
  data/radar/     provider Radar-DPC e RainViewer, ricolorazione dei tile per MapLibre
  ui/radar/       schermata Radar: mappa, animazione, legenda
  ui/nav/         barra in basso e navigazione
```

## Dati

Due chiamate parallele a Open-Meteo a ogni aggiornamento:

1. **best match**: meteo attuale, 14 giorni, orario, probabilità di pioggia, `minutely_15` per le prossime 2 ore;
2. **multi-modello** (`models=ecmwf_ifs,icon_seamless,gfs_seamless,meteofrance_seamless`): temperatura e pioggia per modello.

I nomi dei modelli sono in `WeatherModel` (verificati sull'API il 18/12/2026). Météo-France arriva a circa 4 giorni, ICON a circa 7; oltre restano ECMWF e GFS.

**Affidabilità del giorno**: media tra l'intervallo delle massime e quello delle minime dei modelli. Alta fino a 2,5 °C (con almeno 3 modelli), media fino a 4,5 °C, poi bassa. Soglie empiriche, in `Reliability.kt`.

La cache è il JSON del modello dati unico in Room: la schermata parte subito dagli ultimi dati e si aggiorna in background se hanno più di 15 minuti. Senza rete mostra i dati salvati con l'orario.

## Modelli

Temperatura, pioggia o vento, nelle prossime 48 ore (orario) o nei prossimi 14 giorni (giornaliero: massima, somma della pioggia, raffica massima del vento orario). La linea è la mediana, la fascia va dal minimo al massimo dei modelli e compare solo dove ce ne sono almeno due: a 14 giorni si restringe quando Météo-France e poi ICON finiscono.

- Tocco o trascinamento sul grafico: valori di ogni modello in quell'istante; la tabella passa a quel giorno.
- Tocco su una riga della tabella: la linea di quel modello viene evidenziata in bianco.
- **Dove i modelli divergono**: per temperatura e vento cerca il modello che si discosta dalla mediana degli altri (soglie 3 °C e 15 km/h, per almeno 3 ore di fila) e dice da quando; per la pioggia confronta i totali del periodo, solo tra i modelli che coprono almeno l'80% della finestra. Logica in `ModelsPresenter.kt`, con test sui dati reali.
- La card Affidabilità nella schermata Oggi apre questa schermata.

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
```

## Licenze e attribuzioni

- Dati meteo: [Open-Meteo](https://open-meteo.com/), CC BY 4.0, uso non commerciale.
- Radar: Radar-DPC – Dipartimento della Protezione Civile, CC BY-SA; RainViewer per uso personale.
- Mappa: OpenFreeMap, © OpenMapTiles, dati © OpenStreetMap contributors.
- Font Ubuntu Sans: Ubuntu Font Licence 1.0, testo in [`licenses/`](licenses/UBUNTU-FONT-LICENCE.txt).
