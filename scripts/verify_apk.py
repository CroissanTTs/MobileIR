#!/usr/bin/env python3
"""Check independent APK distribution contents (signature checked separately)."""
import argparse
import hashlib
import json
from pathlib import Path
import zipfile

ROOT = Path(__file__).resolve().parent.parent


def verify(apk, root=ROOT):
    apk, root = Path(apk), Path(root)
    with zipfile.ZipFile(apk) as package:
        names = package.namelist()
        forbidden = [n for n in names if n.startswith('lib/') or n.endswith(('.so', '.raw'))
                     or n.startswith('palettes/')]
        if forbidden:
            raise ValueError('Vendor/native resources in APK: ' + ', '.join(forbidden))
        dex = [n for n in names if n.startswith('classes') and n.endswith('.dex')]
        if 'AndroidManifest.xml' not in names or not dex:
            raise ValueError('Not an Android application package')
        for name in dex:
            data = package.read(name)
            if b'Lcom/parts/mobileir/' in data or b'Lcom/zane/cb360/ComparisonSurface;' in data:
                raise ValueError('Legacy vendor bridge or comparison surface in DEX')
        for name in ('LICENSE', 'NOTICE'):
            if package.read('assets/legal/' + name + '.txt') != (root / name).read_bytes():
                raise ValueError('APK legal text differs: ' + name)
    return {'apk': str(apk.resolve()), 'sha256': hashlib.sha256(apk.read_bytes()).hexdigest(),
            'bytes': apk.stat().st_size, 'dex_files': len(dex), 'native_libraries': 0,
            'vendor_palette_resources': 0, 'legal_texts': ['LICENSE', 'NOTICE']}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('apk', type=Path)
    args = parser.parse_args()
    try:
        print(json.dumps(verify(args.apk), indent=2))
    except (OSError, ValueError, KeyError, zipfile.BadZipFile) as error:
        parser.exit(1, str(error) + '\n')


if __name__ == '__main__':
    main()
