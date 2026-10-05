#!/usr/bin/env python3
"""Export the public allowlist; never package local APKs, captures or keys."""
import argparse
from datetime import datetime,timezone
import hashlib
import json
from pathlib import Path
import re
import subprocess
import zipfile

ROOT=Path(__file__).resolve().parent.parent

def collect(root):
    root=Path(root).resolve()
    config=json.loads((root/'config/source-release.json').read_text())
    names=set(config['required'])
    images=config.get('images',{})
    for name,expected in images.items():
        path=Path(name)
        if (path.is_absolute() or '..' in path.parts or path.parent.as_posix()!='docs/screenshots'
                or path.suffix.lower() not in {'.jpg','.jpeg'} or expected.get('format')!='jpeg'
                or not re.fullmatch('[0-9a-f]{64}',expected.get('sha256',''))):
            raise ValueError('Invalid approved image entry: '+name)
        names.add(name)
    for tree,extensions in config['trees'].items():
        base=root/tree
        if not base.is_dir() or base.is_symlink():raise ValueError('Missing/linked public tree: '+tree)
        for file in base.rglob('*'):
            if any(p in {'__pycache__','.gradle','build'} for p in file.relative_to(base).parts):continue
            if file.is_symlink():raise ValueError('Symlink is not a public source file: '+str(file.relative_to(root)))
            if not file.is_file() or file.name=='.DS_Store':continue
            if file.suffix not in extensions:raise ValueError('Unexpected file in public tree: '+str(file.relative_to(root)))
            names.add(file.relative_to(root).as_posix())
    wrapper=config.get('wrapper')
    if wrapper:names.add(wrapper['path'])
    content={}
    for name in sorted(names):
        relative=Path(name)
        if relative.is_absolute() or '..' in relative.parts:raise ValueError('Invalid manifest path: '+name)
        file=root/relative
        if file.is_symlink() or any(p.is_symlink() for p in file.parents if p!=root and root in p.parents):raise ValueError('Linked source path: '+name)
        if not file.is_file():raise ValueError('Required public source missing: '+name)
        data=file.read_bytes()
        if name in images:
            if hashlib.sha256(data).hexdigest()!=images[name]['sha256']:raise ValueError('Approved image checksum mismatch: '+name)
            if not data.startswith(b'\xff\xd8\xff') or not data.endswith(b'\xff\xd9'):raise ValueError('Invalid approved JPEG image: '+name)
        elif wrapper and name==wrapper['path']:
            if hashlib.sha256(data).hexdigest()!=wrapper['sha256']:raise ValueError('Gradle Wrapper JAR checksum mismatch')
        else:
            if file.suffix in {'.apk','.aab','.so','.raw','.bin','.jks','.keystore','.jar'}:raise ValueError('Private/binary input in source manifest: '+name)
            try:text=data.decode('utf-8')
            except UnicodeDecodeError as error:raise ValueError('Non-text public source: '+name) from error
            if '\x00' in text or re.search(r'-{5}BEGIN (?:[A-Z]+ )?PRIVATE KEY-{5}',text):raise ValueError('Binary/key material in public source: '+name)
        content[name]=data
    if (root/'.git').exists():
        result=subprocess.run(['git','-C',str(root),'ls-files','-z'],check=True,capture_output=True)
        tracked=set(result.stdout.decode().rstrip('\0').split('\0'))-{''}
        unexpected=tracked-set(content)-{'SOURCE_MANIFEST.json'}
        if unexpected:raise ValueError('Tracked paths outside public manifest: '+', '.join(sorted(unexpected)))
    return content

def export(root,output):
    root=Path(root).resolve();output=Path(output).absolute();archive=Path(str(output)+'.zip')
    checksum=archive.with_suffix('.zip.sha256')
    for target in [output,archive,checksum]:
        if target.is_symlink() or target.exists():raise FileExistsError('Choose a new output path; existing or linked exports are never overwritten')
    for parent in output.parents:
        if parent.is_symlink() or (parent.exists() and not parent.is_dir()):raise ValueError('Linked/conflicting output directory: '+str(parent))
    files=collect(root)
    output.mkdir(parents=True)
    for name,data in files.items():
        target=output/name;target.parent.mkdir(parents=True,exist_ok=True);target.write_bytes(data)
        if name.endswith('.sh') or name=='android/gradlew':target.chmod(0o755)
    manifest={'generated_at_utc':datetime.now(timezone.utc).isoformat(),'scope':'MIT project sources and separately attributed Gradle Wrapper; no vendor inputs or private backups','files':{n:hashlib.sha256(d).hexdigest() for n,d in files.items()}}
    (output/'SOURCE_MANIFEST.json').write_text(json.dumps(manifest,ensure_ascii=False,indent=2)+'\n')
    with zipfile.ZipFile(archive,'x',zipfile.ZIP_DEFLATED) as z:
        for file in sorted(output.rglob('*')):
            if file.is_file():z.write(file,output.name+'/'+file.relative_to(output).as_posix())
    digest=hashlib.sha256(archive.read_bytes()).hexdigest()
    with checksum.open('x',encoding='utf-8') as stream:stream.write(digest+'  '+archive.name+'\n')
    return {'source_directory':str(output),'archive':str(archive),'sha256':digest,'files':len(files)}

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--check',action='store_true',help='Validate public inputs and tracked Git paths without exporting')
    parser.add_argument('--output',type=Path,help='New directory to create, with a ZIP beside it')
    args=parser.parse_args()
    if args.check==bool(args.output):parser.error('Choose exactly one of --check or --output')
    try:result={'public_files':len(collect(ROOT))} if args.check else export(ROOT,args.output)
    except (ValueError,FileExistsError) as error:parser.exit(1,str(error)+'\n')
    print(json.dumps(result,indent=2))

if __name__=='__main__':main()
