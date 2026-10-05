#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")/../android"
mkdir -p ../artifacts
bash ./gradlew --no-daemon "$@" :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
python3 - <<'PY'
import json, shutil, sys
from pathlib import Path
sys.path.insert(0,str(Path.cwd().parent))
from scripts.verify_apk import verify

metadata=json.loads(Path('app/build/outputs/apk/debug/output-metadata.json').read_text())
item=metadata['elements'][0]
target=Path('../artifacts')/f"cb360-verification-{item['versionName']}.apk"
shutil.copyfile(Path('app/build/outputs/apk/debug')/item['outputFile'],target)
verify(target)
print(f'APK: {target.resolve()}')
PY
