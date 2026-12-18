# RossWeather

App meteo Android personale: previsioni con incertezza tra modelli, radar e widget in un'unica app.
Requisiti completi in [`docs/BRIEF.md`](docs/BRIEF.md), riferimento grafico in [`docs/mockup/`](docs/mockup/).

![Schermata Oggi](docs/screenshots/oggi.png)

## Stato

| Parte | Stato |
|---|---|
| Struttura progetto (Kotlin, Compose, MVVM, Room, DataStore, Retrofit) | fatto |
| Schermata **Oggi** con dati reali Open-Meteo, cache offline, affidabilità tra modelli | fatto |
| Navigazione in basso (Oggi, Modelli, Radar, Altro) | fatto, le altre tre schermate sono segnaposto |
| Ricerca località, GPS, gestione elenco | da fare (ora c'è solo Torino) |
| Confronto modelli (grafici fascia min-max) | da fare |
| Radar | da fare: prima va scelta la fonte |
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
  ui/nav/         barra in basso e navigazione
```

## Dati

Due chiamate parallele a Open-Meteo a ogni aggiornamento:

1. **best match**: meteo attuale, 14 giorni, orario, probabilità di pioggia, `minutely_15` per le prossime 2 ore;
2. **multi-modello** (`models=ecmwf_ifs,icon_seamless,gfs_seamless,meteofrance_seamless`): temperatura e pioggia per modello.

I nomi dei modelli sono in `WeatherModel` (verificati sull'API il 18/12/2026). Météo-France arriva a circa 4 giorni, ICON a circa 7; oltre restano ECMWF e GFS.

**Affidabilità del giorno**: media tra l'intervallo delle massime e quello delle minime dei modelli. Alta fino a 2,5 °C (con almeno 3 modelli), media fino a 4,5 °C, poi bassa. Soglie empiriche, in `Reliability.kt`.

La cache è il JSON del modello dati unico in Room: la schermata parte subito dagli ultimi dati e si aggiorna in background se hanno più di 15 minuti. Senza rete mostra i dati salvati con l'orario.

## Build

Serve JDK 17+ e l'Android SDK (compileSdk 37.2).

```
./gradlew :app:testDebugUnitTest   # test
./gradlew :app:assembleDebug       # APK in app/build/outputs/apk/debug/
```

## Licenze e attribuzioni

- Dati meteo: [Open-Meteo](https://open-meteo.com/), CC BY 4.0, uso non commerciale.
- Font Ubuntu Sans: Ubuntu Font Licence 1.0, testo in [`licenses/`](licenses/UBUNTU-FONT-LICENCE.txt).
