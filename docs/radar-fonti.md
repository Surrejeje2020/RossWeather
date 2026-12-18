# Fonte radar: verifica del 18/12/2026

Prove fatte dal vivo sulle API, su Torino (45,07 N, 7,69 E).

## Confronto

| Fonte | Copertura Torino | Dettaglio | Storico | Previsione (nowcast) | Chiave | Licenza |
|---|---|---|---|---|---|---|
| **Radar-DPC** (Protezione Civile) | sì, mosaico nazionale | ~1 km, utile fino a zoom 10 | almeno 3 giorni, passo 5 min | no | no | CC BY-SA |
| RainViewer | sì | **zoom massimo 7** | 2 ore, passo 10 min (13 fotogrammi) | **no** (tolto il 01/01/2026) | no | solo uso personale/educativo |
| MeteoSwiss | **no** (copertura fino a 45,82 N) | 1 km | 14 giorni | no | no | CC BY |
| EUMETNET OPERA | **no** (l'Italia non fa parte del mosaico) | 2 km | sì | no | accesso per IP su richiesta | CC BY 4.0 |

Scelta proposta: **Radar-DPC come fonte principale**, RainViewer come riserva dietro la stessa interfaccia `RadarProvider`.

## Radar-DPC: dettagli verificati

- Servizio WMS: `https://radar-geowebcache.protezionecivile.it/service/wms`, versione 1.1.1, `srs=EPSG:3857`, PNG trasparente 256×256.
  Esempio: `...?service=WMS&request=GetMap&layers=radar:sri&styles=&format=image/png&transparent=true&version=1.1.1&tiled=true&time=2026-12-18T11:50:00.000Z&width=256&height=256&srs=EPSG:3857&bbox={bbox-epsg-3857}`.
  Il segnaposto `{bbox-epsg-3857}` è supportato direttamente da MapLibre per le sorgenti raster.
- WMTS: tile matrix set `EPSG:900913` (Web Mercator), ma senza `time` risponde solo per alcuni zoom e con `style` vuoto (`.../radar:sri//EPSG:900913/EPSG:900913:{z}/{y}/{x}`). Il WMS con bbox è più semplice e affidabile.
- Layer utili: `radar:sri` (intensità di pioggia al suolo, mm/h), `radar:vmi` (riflettività massima sulla verticale), `radar:srt1` (pioggia cumulata in 1 h).
- Tempo: parametro `time` in UTC, formato `yyyy-MM-ddTHH:mm:ss.SSSZ`, passo 5 minuti.
- Ritardo: l'ultimo istante annunciato da `GET https://radar-api.protezionecivile.it/findLastProductByType?type=SRI` (risponde anche senza header `origin`) può non essere ancora disegnato: il tile arriva vuoto. Alle 12:04 UTC l'ultimo fotogramma disegnato era quello delle 11:50. Il client deve partire dall'ultimo istante e scartare i fotogrammi vuoti.
- Il server (GeoWebCache, con `tiled=true`) accetta solo riquadri allineati alla griglia dei tile e 256 px: un bbox arbitrario dà HTTP 400. I tile chiesti da MapLibre sono già allineati; il controllo "fotogramma disegnato" usa il tile z4 x=8 y=5 (Nord e Centro Italia).
- Risposta tile: 0,5–1,4 s.
- Licenza: CC BY-SA, citare "Radar-DPC – Dipartimento della Protezione Civile". Le opere derivate dai dati vanno rilasciate con la stessa licenza.
- La REST API di download (`POST /downloadProduct`) restituisce GeoTIFF grezzi e, secondo la documentazione, vuole un header `origin`. Per la mappa non serve.

## RainViewer: dettagli verificati

- `GET https://api.rainviewer.com/public/weather-maps.json`: 13 fotogrammi passati, nessun `nowcast`.
- Tile oltre lo zoom 7: immagine "Zoom Level Not Supported".
- Pagina ufficiale dei cambiamenti: https://www.rainviewer.com/api/transition-faq.html

## Nowcast

Nessuna fonte gratuita verificata offre radar previsto. Per i prossimi minuti l'app usa già `minutely_15` di Open-Meteo (scheda pioggia della schermata Oggi).
Un'estrapolazione del movimento sui fotogrammi DPC è possibile in seguito, ma non è una priorità.
