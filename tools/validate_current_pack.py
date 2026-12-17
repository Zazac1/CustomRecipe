"""Validate the current Universal resource pack and its built ZIP."""

from collections import Counter
import json
from pathlib import Path
import re
import sys
import zipfile

ROOT = Path(__file__).resolve().parents[1]
FORMAT = re.compile(r'%(?:\d+\$)?[-#+ 0,(<]*\d*(?:\.\d+)?[tT]?[a-zA-Z%]')


def load(data):
    def unique(pairs):
        result = {}
        for key, value in pairs:
            if key in result:
                raise ValueError(f'Duplicate JSON key: {key}')
            result[key] = value
        return result
    return json.loads(data.decode('utf-8-sig'), object_pairs_hook=unique)


def check_pack(root=ROOT, mod_workspace=None):
    release = load((root / 'release.json').read_bytes())
    reference = load((root / 'reference/custom-recipe-1.5.4/en_us.json').read_bytes())
    registry = load((root / 'reference/minecraft-languages.json').read_bytes())
    english = load((root / 'assets/customrecipe/lang/en_us.json').read_bytes())
    results = {}
    for path in sorted((root / 'assets/customrecipe/lang').glob('*.json')):
        code = path.stem
        if code not in registry:
            raise ValueError(f'Unregistered language code: {code}')
        values = load(path.read_bytes())
        if set(values) != set(reference):
            raise ValueError(f'{code}: missing or unknown translation keys')
        for key, value in values.items():
            if not isinstance(value, str) or not value.strip():
                raise ValueError(f'{code}: empty or invalid value in {key}')
            if Counter(FORMAT.findall(value)) != Counter(FORMAT.findall(reference[key])):
                raise ValueError(f'{code}: placeholder mismatch in {key}')
            if '\ufffd' in value or re.search(r'ZXQARG|__CR\d|\[(?:8|9)\d{4}\]', value):
                raise ValueError(f'{code}: damaged text or translation marker in {key}')
        if not re.fullmatch(r'[A-Za-z]{2,8}(?:-[A-Za-z0-9]{1,8})*', values['customrecipe.language_tag']):
            raise ValueError(f'{code}: invalid BCP 47 locale tag')
        unchanged = sum(v == english.get(k) for k, v in values.items())
        if not code.startswith('en_') and unchanged > len(values) * .8:
            raise ValueError(f'{code}: mostly unchanged English')
        results[code] = {'keys':len(values), 'same_as_english':unchanged, 'language_tag':values['customrecipe.language_tag']}
    if len(results) != release['language_files']:
        raise ValueError('Language count does not match the release manifest')
    if set(results) & set(release['excluded_locales']):
        raise ValueError('An excluded locale is still shipped')
    context = load((root / 'reference/context.json').read_bytes())
    if set(release['game_versions']) != set(context['mod_game_versions']):
        raise ValueError('Release Minecraft compatibility does not match the mod')
    config = load((root / 'pack.mcmeta').read_bytes())['pack']
    if config['pack_format'] != 15 or config['supported_formats'] != [6,64] or config['min_format'] != 6 or config['max_format'] != [97,1]:
        raise ValueError('Universal resource pack metadata changed unexpectedly')
    if release['version_number'] not in config['description']:
        raise ValueError('The pack description does not contain its release version')
    variants = {}
    if mod_workspace:
        for path in sorted(Path(mod_workspace).glob('*/src/main/resources/assets/customrecipe/lang/en_us.json')):
            variant = load(path.read_bytes())
            if set(variant) != set(reference):
                raise ValueError(f'{path}: mod variant key mismatch')
            if any(Counter(FORMAT.findall(v)) != Counter(FORMAT.findall(reference[k])) for k,v in variant.items()):
                raise ValueError(f'{path}: mod variant format mismatch')
            variants[path.relative_to(mod_workspace).parts[0]] = len(variant)
        # Match branch names, so a duplicate checkout cannot hide a missing port.
        expected = {
            'Fabric_1.20.1', 'Fabric_1.21.1', 'Fabric_1.21.8', 'Fabric_1.21.10',
            'Fabric_1.21.11', 'Fabric_26.1.x', 'Fabric_26.2', 'Fabric_26.3', 'Fabric_26.4',
            'Forge_1.16.5', 'Forge_1.18.2', 'Forge_1.19.2', 'Forge_1.20.1',
            'NeoForge_1.21.1', 'NeoForge_1.21.11', 'NeoForge_26.1.2',
            'NeoForge_26.2', 'NeoForge_26.3',
        }
        missing = expected.difference(variants)
        if missing:
            raise ValueError('Missing mod variants: ' + ', '.join(sorted(missing)))
    files = [root / 'pack.mcmeta', root / 'pack.png']
    files.extend(p for p in (root / 'assets').rglob('*') if p.is_file())
    if any(p.is_symlink() for p in files):
        raise ValueError('Symbolic links are not allowed')
    archive_path = root / 'build' / release['archive_filename']
    if not archive_path.is_file():
        raise ValueError('Build the release ZIP before validating it')
    with zipfile.ZipFile(archive_path) as archive:
        if len(archive.namelist()) != len(set(archive.namelist())) or archive.testzip() is not None:
            raise ValueError('Corrupt ZIP or duplicate archive entries')
        actual = {name:archive.read(name) for name in archive.namelist() if not name.endswith('/')}
        expected = {p.relative_to(root).as_posix():p.read_bytes() for p in files}
        if actual != expected:
            raise ValueError('The built ZIP does not match current pack sources')
    return {'status':'PASS','version_number':release['version_number'], 'language_files':len(results),
            'keys_per_language':len(reference), 'complete_language_files':len(results),
            'english_copy_locales':[], 'minecraft_versions':release['game_versions'],
            'zip_files':len(actual), 'mod_variants_checked':variants, 'locales':results,
            'linguistic_review':'New completions are machine-assisted; no native-speaker review claimed',
            'known_limit':'Legacy Minecraft can show a newer-pack warning for the shared pack_format 15'}


def main():
    import argparse
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--mod-workspace',type=Path)
    args = parser.parse_args()
    result = check_pack(mod_workspace=args.mod_workspace)
    (ROOT / 'validation/current-pack-verification.json').write_text(json.dumps(result,ensure_ascii=False,indent=2)+'\n',encoding='utf-8',newline='\n')
    print(json.dumps({key:value for key,value in result.items() if key != 'locales'},ensure_ascii=True,indent=2))


if __name__ == '__main__':
    try:
        main()
    except Exception as error:
        print(f'FAIL: {error}',file=sys.stderr)
        sys.exit(1)
