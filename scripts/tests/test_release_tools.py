import hashlib
import importlib.util
import json
from pathlib import Path
import tempfile
import subprocess
import unittest
import zipfile

SCRIPTS=Path(__file__).resolve().parents[1]

def module(name):
    path=SCRIPTS/(name+'.py')
    if not path.exists():raise AssertionError('Release tool missing: '+name)
    spec=importlib.util.spec_from_file_location(name,path)
    value=importlib.util.module_from_spec(spec);spec.loader.exec_module(value)
    return value

class SourceExportTests(unittest.TestCase):
    def fixture(self,root):
        (root/'config').mkdir();(root/'src').mkdir()
        (root/'README.md').write_text('Public README\n')
        (root/'LICENSE').write_text('MIT License\n')
        (root/'src/Main.java').write_text('class Main {}\n')
        (root/'config/source-release.json').write_text(json.dumps({'required':['README.md','LICENSE','config/source-release.json'],'trees':{'src':['.java']},'wrapper':None}))
    def approved_image(self,root,data=b'\xff\xd8\xff\xe0CB360 screenshot\xff\xd9'):
        name='docs/screenshots/example.jpg'
        image=root/name;image.parent.mkdir(parents=True,exist_ok=True);image.write_bytes(data)
        config=json.loads((root/'config/source-release.json').read_text())
        config['images']={name:{'format':'jpeg','sha256':hashlib.sha256(data).hexdigest()}}
        (root/'config/source-release.json').write_text(json.dumps(config))
        return name,image
    def test_explicit_hash_checked_screenshot_is_exported_unchanged(self):
        exporter=module('export_source')
        with tempfile.TemporaryDirectory() as folder:
            root=Path(folder).resolve()/'project';root.mkdir();self.fixture(root)
            name,image=self.approved_image(root)
            (image.parent/'private.jpg').write_bytes(b'private unreviewed image')
            output=Path(folder).resolve()/'public';result=exporter.export(root,output)
            self.assertTrue((output/name).is_file())
            self.assertEqual((output/name).read_bytes(),image.read_bytes())
            self.assertFalse((output/'docs/screenshots/private.jpg').exists())
            with zipfile.ZipFile(result['archive']) as z:self.assertEqual(z.read('public/'+name),image.read_bytes())
    def test_modified_approved_screenshot_is_rejected(self):
        exporter=module('export_source')
        with tempfile.TemporaryDirectory() as folder:
            root=Path(folder).resolve()/'project';root.mkdir();self.fixture(root)
            _,image=self.approved_image(root)
            image.write_bytes(b'\xff\xd8\xff\xe0changed\xff\xd9')
            with self.assertRaisesRegex(ValueError,'checksum'):exporter.collect(root)
    def test_binary_disguised_as_an_approved_screenshot_is_rejected(self):
        exporter=module('export_source')
        with tempfile.TemporaryDirectory() as folder:
            root=Path(folder).resolve()/'project';root.mkdir();self.fixture(root)
            self.approved_image(root,b'PK\x03\x04not a screenshot')
            with self.assertRaisesRegex(ValueError,'image'):exporter.collect(root)
    def test_image_path_without_explicit_hash_is_rejected(self):
        exporter=module('export_source')
        with tempfile.TemporaryDirectory() as folder:
            root=Path(folder).resolve()/'project';root.mkdir();self.fixture(root)
            name,_=self.approved_image(root)
            config=json.loads((root/'config/source-release.json').read_text())
            config['images']={};config['required'].append(name)
            (root/'config/source-release.json').write_text(json.dumps(config))
            with self.assertRaises(ValueError):exporter.collect(root)
    def test_export_preserves_required_source_and_excludes_private_inputs(self):
        exporter=module('export_source')
        with tempfile.TemporaryDirectory() as folder:
            root=Path(folder).resolve()/'project';root.mkdir();self.fixture(root)
            for name in ['diagnostics/CB360.apk','artifacts/image.png','analysis/decompiled.java','signing/secret.jks','android/local.properties']:
                p=root/name;p.parent.mkdir(exist_ok=True,parents=True);p.write_bytes(b'private')
            output=Path(folder).resolve()/'public';result=exporter.export(root,output)
            self.assertTrue((output/'LICENSE').is_file());self.assertTrue((output/'src/Main.java').is_file())
            self.assertFalse((output/'diagnostics').exists());self.assertFalse((output/'android/local.properties').exists())
            with zipfile.ZipFile(result['archive']) as z:
                self.assertIn('public/src/Main.java',z.namelist())
                self.assertEqual(z.read('public/src/Main.java'),(root/'src/Main.java').read_bytes())
            manifest=json.loads((output/'SOURCE_MANIFEST.json').read_text())
            self.assertEqual(manifest['files']['src/Main.java'],hashlib.sha256((root/'src/Main.java').read_bytes()).hexdigest())
    def test_symlink_in_public_source_is_rejected_before_creating_output(self):
        exporter=module('export_source')
        with tempfile.TemporaryDirectory() as folder:
            root=Path(folder).resolve()/'project';root.mkdir();self.fixture(root)
            private=Path(folder).resolve()/'secret';private.write_text('outside input')
            (root/'src/Main.java').unlink();(root/'src/Main.java').symlink_to(private)
            output=Path(folder).resolve()/'public'
            with self.assertRaises(ValueError):exporter.export(root,output)
            self.assertFalse(output.exists())
    def test_unknown_binary_or_private_key_in_public_tree_is_rejected(self):
        exporter=module('export_source')
        with tempfile.TemporaryDirectory() as folder:
            root=Path(folder).resolve()/'project';root.mkdir();self.fixture(root)
            (root/'src/secret.so').write_bytes(b'\x7fELF')
            with self.assertRaises(ValueError):exporter.collect(root)
            (root/'src/secret.so').unlink()
            (root/'src/Main.java').write_text('-'*5+'BEGIN PRIVATE KEY'+'-'*5)
            with self.assertRaises(ValueError):exporter.collect(root)
    def test_existing_destination_is_never_overwritten(self):
        exporter=module('export_source')
        with tempfile.TemporaryDirectory() as folder:
            root=Path(folder).resolve()/'project';root.mkdir();self.fixture(root)
            output=Path(folder).resolve()/'public';output.mkdir();(output/'keep.txt').write_text('keep')
            with self.assertRaises(FileExistsError):exporter.export(root,output)
            self.assertEqual((output/'keep.txt').read_text(),'keep')
    def test_versioned_directory_keeps_full_version_in_archive_name(self):
        exporter=module('export_source')
        with tempfile.TemporaryDirectory() as folder:
            root=Path(folder).resolve()/'project';root.mkdir();self.fixture(root)
            result=exporter.export(root,Path(folder).resolve()/'thermal-source-0.3.11')
            self.assertEqual(Path(result['archive']).name,'thermal-source-0.3.11.zip')
    def test_forced_tracked_private_input_is_rejected(self):
        exporter=module('export_source')
        with tempfile.TemporaryDirectory() as folder:
            root=Path(folder).resolve()/'project';root.mkdir();self.fixture(root)
            subprocess.run(['git','init','-q',str(root)],check=True,capture_output=True)
            (root/'factory.apk').write_bytes(b'private')
            subprocess.run(['git','-C',str(root),'add','factory.apk'],check=True,capture_output=True)
            with self.assertRaisesRegex(ValueError,'Tracked paths'):exporter.collect(root)
    def test_linked_archive_sidecar_or_output_parent_cannot_write_outside(self):
        exporter=module('export_source')
        for component in ['directory','archive','checksum','parent']:
            with self.subTest(component=component),tempfile.TemporaryDirectory() as folder:
                base=Path(folder).resolve();root=base/'project';root.mkdir();self.fixture(root)
                output=base/'public';outside=base/'outside'
                if component=='parent':
                    outside.mkdir();(base/'linked').symlink_to(outside,target_is_directory=True)
                    output=base/'linked/public'
                else:
                    linked={'directory':output,'archive':base/'public.zip','checksum':base/'public.zip.sha256'}[component]
                    linked.symlink_to(outside)
                with self.assertRaises((ValueError,FileExistsError)):exporter.export(root,output)
                self.assertFalse(outside.exists() if component!='parent' else any(outside.iterdir()))
                if component!='directory':self.assertFalse(output.exists())

if __name__=='__main__':unittest.main()
