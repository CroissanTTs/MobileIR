import importlib.util
from pathlib import Path
import tempfile
import unittest
import zipfile

path = Path(__file__).resolve().parents[1] / 'verify_apk.py'
spec = importlib.util.spec_from_file_location('verify_apk', path)
auditor = importlib.util.module_from_spec(spec)
spec.loader.exec_module(auditor)


class ApkDistributionTests(unittest.TestCase):
    def package(self, folder, extra=None, notice=b'NOTICE'):
        root = Path(folder)
        (root / 'LICENSE').write_bytes(b'MIT')
        (root / 'NOTICE').write_bytes(b'NOTICE')
        apk = root / 'application.apk'
        entries = {'AndroidManifest.xml': b'manifest', 'classes.dex': b'dex fixture',
                   'assets/legal/LICENSE.txt': b'MIT', 'assets/legal/NOTICE.txt': notice}
        entries.update(extra or {})
        with zipfile.ZipFile(apk, 'w') as archive:
            for name, data in entries.items():
                archive.writestr(name, data)
        return apk, root

    def test_accepts_independent_contents_and_matching_embedded_legal_text(self):
        with tempfile.TemporaryDirectory() as folder:
            apk, root = self.package(folder)
            result = auditor.verify(apk, root)
            self.assertEqual(result['native_libraries'], 0)
            self.assertEqual(result['vendor_palette_resources'], 0)
            self.assertEqual(len(result['sha256']), 64)

    def test_rejects_native_and_vendor_resources_in_any_package(self):
        for name in ('lib/arm64-v8a/libNativeCore.so', 'assets/native.so', 'palettes/rainbow.raw'):
            with self.subTest(name=name), tempfile.TemporaryDirectory() as folder:
                apk, root = self.package(folder, {name: b'private input'})
                with self.assertRaisesRegex(ValueError, 'resources'):
                    auditor.verify(apk, root)

    def test_rejects_legacy_bridge_in_secondary_dex(self):
        with tempfile.TemporaryDirectory() as folder:
            apk, root = self.package(folder, {'classes2.dex': b'Lcom/parts/mobileir/mobileirparts/jni/NativeCore;'})
            with self.assertRaisesRegex(ValueError, 'Legacy'):
                auditor.verify(apk, root)

    def test_rejects_stale_legal_text(self):
        with tempfile.TemporaryDirectory() as folder:
            apk, root = self.package(folder, notice=b'old NOTICE')
            with self.assertRaisesRegex(ValueError, 'legal text'):
                auditor.verify(apk, root)


if __name__ == '__main__':
    unittest.main()
