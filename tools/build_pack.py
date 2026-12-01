"""Zip the resource pack from the repository root, without repository tooling."""

import argparse
import json
from pathlib import Path
import zipfile

ROOT = Path(__file__).resolve().parents[1]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    manifest = json.loads((ROOT / 'release.json').read_text('utf-8'))
    parser.add_argument('--output', type=Path, default=ROOT / 'build' / manifest['archive_filename'])
    args = parser.parse_args()
    files = [ROOT / 'pack.mcmeta', ROOT / 'pack.png']
    files.extend(sorted(p for p in (ROOT / 'assets').rglob('*') if p.is_file()))
    if not (ROOT / 'assets/customrecipe/lang').is_dir() or any(not p.is_file() for p in files):
        raise SystemExit('Missing root resource pack files')
    if any(p.is_symlink() for p in files):
        raise SystemExit('Symbolic links are not allowed in the resource pack')
    target = args.output.resolve()
    if target in (p.resolve() for p in files) or target.is_relative_to(ROOT / 'assets'):
        raise SystemExit('The output ZIP must not overwrite pack sources or be stored inside assets/')
    target.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(target, 'w', compression=zipfile.ZIP_DEFLATED) as archive:
        for path in files:
            archive.write(path, path.relative_to(ROOT).as_posix())
    print(f'Created {target.name}: {len(files)} pack files, without an enclosing folder')


if __name__ == '__main__':
    main()
