"""Verify archived translation packs without changing their original bytes."""

import argparse
import binascii
from collections import Counter
import hashlib
import json
from pathlib import Path, PurePosixPath
import re
import stat
import struct
import sys
import zipfile

ROOT = Path(__file__).resolve().parents[1]
FORMAT = re.compile(r'%(?:(\d+)\$)?([-#+ 0,(<]*)\d*(?:\.\d+)?([tT]?)([a-zA-Z%])')
ENGLISH_VARIANTS = {'en_us', 'en_gb', 'en_au', 'en_ca', 'en_nz', 'enp', 'enws'}


def load_json(data):
    def unique(pairs):
        result = {}
        for key, value in pairs:
            if key in result:
                raise ValueError(f'Duplicate JSON key: {key}')
            result[key] = value
        return result
    return json.loads(data.decode('utf-8-sig'), object_pairs_hook=unique)


def placeholders(value):
    arguments = []
    implicit = 0
    previous = None
    for match in FORMAT.finditer(value):
        index, flags, date, conversion = match.groups()
        if conversion in {'%', 'n'} and not date:
            continue
        if '<' in flags:
            if previous is None:
                raise ValueError('Relative format placeholder has no previous argument')
            argument = previous
        elif index:
            argument = int(index)
        else:
            implicit += 1
            argument = implicit
        previous = argument
        arguments.append((argument, date.lower() + conversion.lower()))
    return Counter(arguments)


def png_dimensions(data):
    if data[:8] != b'\x89PNG\r\n\x1a\n':
        raise ValueError('Invalid PNG signature')
    offset = 8
    dimensions = None
    ended = False
    while offset + 12 <= len(data):
        length = struct.unpack('>I', data[offset:offset + 4])[0]
        kind = data[offset + 4:offset + 8]
        payload = data[offset + 8:offset + 8 + length]
        checksum = data[offset + 8 + length:offset + 12 + length]
        if len(payload) != length or len(checksum) != 4:
            raise ValueError('Truncated PNG chunk')
        if binascii.crc32(kind + payload) & 0xFFFFFFFF != struct.unpack('>I', checksum)[0]:
            raise ValueError('PNG chunk checksum mismatch')
        if kind == b'IHDR':
            dimensions = struct.unpack('>II', payload[:8])
        if kind == b'IEND':
            ended = True
            break
        offset += length + 12
    if not ended or not dimensions or min(dimensions) <= 0:
        raise ValueError('PNG is missing a valid header or end chunk')
    return dimensions


def verify_release(directory, reference, languages, mod_versions):
    metadata = load_json((directory / 'modrinth-version.json').read_bytes())
    findings = []
    translations = {}

    def note(level, code, message):
        findings.append({'status': level, 'code': code, 'message': message})

    for file in metadata['files']:
        archive = directory / file['filename']
        data = archive.read_bytes()
        for algorithm, expected in file['hashes'].items():
            if hashlib.new(algorithm, data).hexdigest() != expected:
                raise ValueError(f'{archive.name}: {algorithm} mismatch')
        if len(data) != file['size']:
            raise ValueError(f'{archive.name}: size mismatch')
        with zipfile.ZipFile(archive) as pack:
            names = pack.namelist()
            if len(names) != len(set(names)):
                raise ValueError('Duplicate ZIP entries')
            if sum(entry.file_size for entry in pack.infolist()) > 32 * 1024 * 1024:
                raise ValueError('Archive exceeds the review size limit')
            if pack.testzip() is not None:
                raise ValueError('ZIP CRC check failed')
            for entry in pack.infolist():
                path = PurePosixPath(entry.filename)
                if path.is_absolute() or '..' in path.parts or '\\' in entry.filename or ':' in entry.filename:
                    raise ValueError(f'Unsafe archive path: {entry.filename}')
                if stat.S_ISLNK(entry.external_attr >> 16):
                    raise ValueError('Archive contains a symbolic link')
                if entry.is_dir():
                    continue
                if entry.filename in {'pack.mcmeta', 'pack.png'}:
                    continue
                if not re.fullmatch(r'assets/customrecipe/lang/[a-z0-9_]+\.json', entry.filename):
                    raise ValueError(f'Unexpected resource path: {entry.filename}')
                locale = path.stem
                translation = load_json(pack.read(entry))
                if not isinstance(translation, dict):
                    raise ValueError(f'{locale}: translation must be a JSON object')
                for key, value in translation.items():
                    if not isinstance(value, str) or not value.strip():
                        raise ValueError(f'{locale}: invalid or empty value for {key}')
                    if key in reference and placeholders(value) != placeholders(reference[key]):
                        raise ValueError(f'{locale}: incompatible placeholders for {key}')
                if locale not in languages:
                    note('WARN', 'unknown_locale', f'{locale} is not registered by the Minecraft reference client')
                if 'customrecipe.language_tag' in translation:
                    tag = translation['customrecipe.language_tag']
                    if not re.fullmatch(r'[A-Za-z]{2,8}(?:-[A-Za-z0-9]{1,8})*', tag):
                        raise ValueError(f'{locale}: invalid BCP 47 language tag {tag!r}')
                    if locale in {'en_us', 'en_gb', 'fr_fr', 'es_es', 'it_it'} and tag.lower() != locale.replace('_', '-'):
                        raise ValueError(f'{locale}: language tag points to another locale')
                missing = sorted(set(reference) - set(translation))
                unknown = sorted(set(translation) - set(reference))
                english = sum(value == reference.get(key) for key, value in translation.items())
                english_copy = locale not in ENGLISH_VARIANTS and english / len(translation) > 0.9
                info = languages.get(locale, {})
                translations[locale] = {
                    'name': info.get('name', locale), 'region': info.get('region', ''),
                    'keys': len(translation), 'missing_keys': missing, 'unknown_keys': unknown,
                    'same_as_english_values': english, 'mostly_english_non_english_locale': english_copy,
                    'key_coverage': 'complete' if not missing else 'partial',
                }
                if unknown:
                    note('WARN', 'unknown_keys', f'{locale}: {len(unknown)} keys are not in Custom Recipe 1.5.4')
            pack_metadata = load_json(pack.read('pack.mcmeta'))
            config = pack_metadata['pack']
            if not isinstance(config.get('description'), (str, dict, list)):
                raise ValueError('Missing pack description')
            # Hybrid metadata supports legacy readers and the modern 97.1 reader.
            if config.get('pack_format') != 15 or config.get('supported_formats') != [6, 64]:
                raise ValueError('Unexpected legacy resource pack range')
            if config.get('min_format') != 6 or config.get('max_format') != [97, 1]:
                raise ValueError('Unexpected modern resource pack range')
            png = png_dimensions(pack.read('pack.png'))
            note('PASS', 'archive', 'Download hashes, byte size, ZIP integrity and safe resource paths match')
            note('PASS', 'languages', f'{len(translations)} UTF-8 language files; no duplicate IDs, empty values or placeholder mismatches')
            note('PASS', 'pack_metadata', 'Hybrid legacy/modern metadata covers resource formats 6 through 97.1')
            note('PASS', 'icon', f'PNG chunk checksums verified; dimensions {png[0]} x {png[1]}')
    complete = sorted(locale for locale, info in translations.items() if not info['missing_keys'])
    partial = len(translations) - len(complete)
    english_copies = sorted(locale for locale, info in translations.items() if info['mostly_english_non_english_locale'])
    if partial:
        note('WARN', 'partial_coverage', f'{partial} language files do not cover all {len(reference)} current keys')
    if english_copies:
        note('WARN', 'english_copies', f'{len(english_copies)} non-English locales contain over 90% unchanged English values')
    missing_versions = sorted(set(mod_versions) - set(metadata['game_versions']))
    if missing_versions:
        note('WARN', 'modrinth_versions', f'Modrinth omits supported mod game versions: {", ".join(missing_versions)}')
    if not any(d.get('project_id') == 'nGLLzNcJ' and d['dependency_type'] == 'required' for d in metadata['dependencies']):
        raise ValueError('Missing required Custom Recipe dependency')
    note('WARN', 'legacy_pack_warning', 'Older Minecraft clients may show a newer-pack warning because the shared legacy pack_format is 15')
    return {
        'version': metadata['version_number'], 'modrinth_id': metadata['id'],
        'technical_status': 'PASS', 'language_files': len(translations),
        'complete_key_coverage': complete, 'partial_language_files': partial,
        'mostly_english_locales': english_copies, 'metadata': config,
        'findings': findings, 'locales': dict(sorted(translations.items())),
    }, translations


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--mod-workspace', type=Path)
    args = parser.parse_args()
    reference = load_json((ROOT / 'reference/custom-recipe-1.5.4/en_us.json').read_bytes())
    context = load_json((ROOT / 'reference/context.json').read_bytes())
    languages = load_json((ROOT / 'reference/minecraft-languages.json').read_bytes())
    report = {'scope': 'Resource pack files and metadata; not an in-game functional or comprehensive linguistic test',
              'reference_mod_version': '1.5.4', 'reference_keys': len(reference), 'releases': [], 'diff': []}
    if args.mod_workspace:
        variants = {}
        for path in sorted(args.mod_workspace.glob('*/src/main/resources/assets/customrecipe/lang/en_us.json')):
            variant = load_json(path.read_bytes())
            if set(variant) != set(reference):
                raise ValueError(f'{path.parts[-8]}: reference key set differs')
            if any(placeholders(value) != placeholders(reference[key]) for key, value in variant.items()):
                raise ValueError(f'{path}: format arguments differ from the shared reference')
            variants[path.relative_to(args.mod_workspace).parts[0]] = len(variant)
        if len(variants) != 17:
            raise ValueError(f'Expected 17 mod variants, found {len(variants)}')
        report['mod_variants_checked'] = variants
    previous = None
    previous_version = None
    for directory in sorted((ROOT / 'releases').iterdir(), key=lambda p: tuple(map(int, p.name.split('.')))):
        if not directory.is_dir():
            continue
        result, translations = verify_release(directory, reference, languages, context['mod_game_versions'])
        if previous is not None:
            changed = {}
            for locale, current in translations.items():
                earlier = previous.get(locale, {})
                added = sorted(set(current) - set(earlier))
                modified = sorted(key for key in set(current) & set(earlier) if current[key] != earlier[key])
                removed = sorted(set(earlier) - set(current))
                if added or modified or removed:
                    changed[locale] = {'added_keys': added, 'modified_keys': modified, 'removed_keys': removed}
            report['diff'].append({'from': previous_version, 'to': result['version'], 'changed_languages': changed})
            if '57 languages' in load_json((directory / 'modrinth-version.json').read_bytes()).get('changelog', '') and len(changed) != 57:
                result['findings'].append({'status': 'WARN', 'code': 'changelog_mismatch',
                    'message': f'The changelog claims corrections in 57 languages, but only {len(changed)} files differ, with additions only'})
        report['releases'].append(result)
        previous, previous_version = translations, result['version']
    # Historical archives are immutable. Current development sources are checked
    # separately when they represent a newer version than the archived releases.
    latest = report['releases'][-1]
    release_dir = ROOT / 'releases' / latest['version']
    metadata = load_json((release_dir / 'modrinth-version.json').read_bytes())
    with zipfile.ZipFile(release_dir / metadata['files'][0]['filename']) as pack:
        archive_files = {name: pack.read(name) for name in pack.namelist() if not name.endswith('/')}
    pack_files = [ROOT / 'pack.mcmeta', ROOT / 'pack.png']
    pack_files.extend(p for p in (ROOT / 'assets').rglob('*') if p.is_file())
    editable = {p.relative_to(ROOT).as_posix(): p.read_bytes() for p in pack_files}
    manifest_path = ROOT / 'release.json'
    manifest = load_json(manifest_path.read_bytes()) if manifest_path.exists() else None
    if not manifest or manifest['version_number'] == latest['version']:
        if editable != archive_files:
            raise ValueError('Editable resource-pack sources differ from the original latest archive')
        report['latest_sources_match_original_archive'] = True
    else:
        from validate_current_pack import check_pack
        current = check_pack(mod_workspace=args.mod_workspace)
        report['current_pack'] = {'version_number':current['version_number'], 'status':current['status'],
                                  'language_files':current['language_files'], 'keys_per_language':current['keys_per_language']}
        report['historical_archives_preserved'] = True
    report['editable_source_root'] = '.'
    report['in_game_test'] = False
    report['comprehensive_linguistic_review'] = False
    destination = ROOT / 'validation/pack-verification.json'
    destination.parent.mkdir(exist_ok=True)
    destination.write_text(json.dumps(report, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print(json.dumps({
        'technical_status': 'PASS', 'reference_keys': len(reference),
        'releases': [{'version': r['version'], 'languages': r['language_files'],
                     'complete_key_coverage': r['complete_key_coverage'],
                     'partial_language_files': r['partial_language_files'],
                     'mostly_english_locales': r['mostly_english_locales'],
                     'warnings': [f for f in r['findings'] if f['status'] == 'WARN']} for r in report['releases']],
        'in_game_test': False,
    }, ensure_ascii=True, indent=2))


if __name__ == '__main__':
    try:
        main()
    except Exception as error:
        print(f'FAIL: {error}', file=sys.stderr)
        sys.exit(1)
