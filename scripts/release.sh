#!/usr/bin/env bash
# Costruisce l'APK di release firmato, ne calcola lo SHA-256 e scrive latest.json in dist/.
#
# Firma: keystore.properties nella radice del progetto (fuori da git) oppure le variabili
# ROSSWEATHER_KEYSTORE, ROSSWEATHER_KEYSTORE_PASSWORD (e facoltative ROSSWEATHER_KEY_ALIAS,
# ROSSWEATHER_KEY_PASSWORD). Note di rilascio: note-di-rilascio/<versionName>.md (obbligatorie).
# Se è impostata EXPECTED_TAG (la GitHub Action la imposta), deve valere v<versionName>.
set -euo pipefail
cd "$(dirname "$0")/.."

REPO="${GITHUB_REPOSITORY:-surrejeje2020/rossweather}"

./gradlew --no-daemon --quiet :app:assembleRelease

META=app/build/outputs/apk/release/output-metadata.json
read -r VERSION_CODE VERSION_NAME APK_NAME < <(python3 -I - "$META" <<'PY'
import json, sys
e = json.load(open(sys.argv[1]))["elements"][0]
print(e["versionCode"], e["versionName"], e["outputFile"])
PY
)
APK="app/build/outputs/apk/release/$APK_NAME"

if [[ "$APK_NAME" == *unsigned* ]]; then
  echo "Errore: APK non firmato. Configura keystore.properties o le variabili ROSSWEATHER_KEYSTORE*." >&2
  exit 1
fi
if [[ -n "${EXPECTED_TAG:-}" && "$EXPECTED_TAG" != "v$VERSION_NAME" ]]; then
  echo "Errore: il tag $EXPECTED_TAG non corrisponde a versionName $VERSION_NAME (atteso v$VERSION_NAME)." >&2
  exit 1
fi
# versionCode deve superare quello già pubblicato, altrimenti l'app non vede l'aggiornamento.
read -r PUB_CODE PUB_NAME < <(curl -fsSL "https://github.com/$REPO/releases/latest/download/latest.json" 2>/dev/null \
  | python3 -I -c 'import json,sys; d=json.load(sys.stdin); print(d["versionCode"], d["versionName"])' 2>/dev/null) || true
# Stessa versione già pubblicata: è una nuova corsa della stessa release, si sostituiscono i file.
if [[ -n "${PUB_CODE:-}" && "$VERSION_CODE" -le "$PUB_CODE" && "$VERSION_NAME" != "$PUB_NAME" ]]; then
  echo "Errore: versionCode $VERSION_CODE non supera quello pubblicato ($PUB_CODE, $PUB_NAME)." >&2
  exit 1
fi
NOTES="note-di-rilascio/$VERSION_NAME.md"
if [[ ! -s "$NOTES" ]]; then
  echo "Errore: mancano le note di rilascio in $NOTES." >&2
  exit 1
fi

# Controllo della firma con apksigner (stesso strumento usato da Android).
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [[ -z "$SDK" && -f local.properties ]]; then SDK="$(sed -n 's/^sdk.dir=//p' local.properties)"; fi
APKSIGNER="$(ls -d "$SDK"/build-tools/*/apksigner 2>/dev/null | sort -V | tail -n1)"
if [[ -n "$APKSIGNER" ]]; then
  CERTS="$("$APKSIGNER" verify --print-certs "$APK" 2>/dev/null)" || { echo "Errore: firma non valida." >&2; exit 1; }
  echo "$CERTS" | grep -E 'certificate (DN|SHA-256)' | head -n2
else
  echo "Attenzione: apksigner non trovato, firma non verificata." >&2
fi

rm -rf dist && mkdir -p dist
OUT="dist/RossWeather-$VERSION_NAME.apk"
cp "$APK" "$OUT"
SHA="$(sha256sum "$OUT" | cut -d' ' -f1)"
echo "$SHA  RossWeather-$VERSION_NAME.apk" > "$OUT.sha256"
cp "$NOTES" dist/notes.md

python3 -I - "$OUT" "$SHA" "$VERSION_CODE" "$VERSION_NAME" "$REPO" "$NOTES" <<'PY' > dist/latest.json
import datetime, json, os, sys
out, sha, code, name, repo, notes = sys.argv[1:]
print(json.dumps({
    "versionCode": int(code),
    "versionName": name,
    "apkUrl": f"https://github.com/{repo}/releases/download/v{name}/{os.path.basename(out)}",
    "sha256": sha,
    "size": os.path.getsize(out),
    "notes": open(notes, encoding="utf-8").read().strip(),
    "minSdk": 26,
    "publishedAt": datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
}, ensure_ascii=False, indent=2))
PY

echo "Pronto in dist/: $(basename "$OUT") (versionCode $VERSION_CODE), SHA-256 $SHA"
