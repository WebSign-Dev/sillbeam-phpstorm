"""Fail-closed ZIP identity, content and JUnit report gates (standard library only)."""
import argparse
import hashlib
import io
import os
from pathlib import Path, PurePosixPath
import re
import stat
import tempfile
import xml.etree.ElementTree as ET
import zipfile


MAX_CANDIDATE_BYTES = 16 * 1024 * 1024
MAX_ARTIFACT_BYTES = MAX_CANDIDATE_BYTES + 64 * 1024


def record(path):
    digest = hashlib.sha256(path.read_bytes()).hexdigest()
    path.with_suffix(path.suffix + '.sha256').write_text(f'{digest}  {path.name}\n', encoding='utf-8')
    return digest


def verify(path, expected):
    if not expected or not re.fullmatch(r'[0-9a-f]{64}', expected):
        raise ValueError('Expected upstream SHA-256 is required')
    actual = hashlib.sha256(path.read_bytes()).hexdigest()
    if path.with_suffix(path.suffix + '.sha256').read_text(encoding='utf-8') != f'{actual}  {path.name}\n' or actual != expected:
        raise ValueError('Candidate ZIP/sidecar differs from upstream SHA-256')


def unpack_candidate(download, path, expected):
    if download.is_symlink() or not download.is_dir():
        raise ValueError('Expected an isolated artifact download directory')
    files = list(download.iterdir())
    if len(files) != 1 or files[0].is_symlink() or not files[0].is_file():
        raise ValueError('Expected one regular artifact archive')
    artifact = files[0]
    if artifact.stat().st_size > MAX_ARTIFACT_BYTES:
        raise ValueError('Artifact archive exceeds the size limit')

    sidecar = path.with_suffix(path.suffix + '.sha256')
    limits = {path.name: MAX_CANDIDATE_BYTES, sidecar.name: len(path.name.encode('utf-8')) + 67}
    path.parent.mkdir(parents=True, exist_ok=True)
    if path.parent.is_symlink() or any(path.parent.iterdir()):
        raise ValueError('Candidate destination must be an empty directory')
    with zipfile.ZipFile(artifact) as archive, tempfile.TemporaryDirectory(dir=path.parent) as temp:
        entries = archive.infolist()
        if len(entries) != len(limits) or {e.filename for e in entries} != limits.keys():
            raise ValueError('Expected exactly the candidate ZIP and its checksum')
        for entry in entries:
            if (entry.orig_filename != entry.filename or entry.create_system != 3
                    or not stat.S_ISREG(entry.external_attr >> 16)):
                raise ValueError('Artifact contains a non-regular entry')
            limit = limits[entry.filename]
            if not 0 < entry.file_size <= limit or entry.compress_size > MAX_ARTIFACT_BYTES:
                raise ValueError('Artifact entry exceeds the size limit')
            with archive.open(entry) as source:
                data = source.read(limit + 1)
            if len(data) != entry.file_size:
                raise ValueError('Artifact entry size differs from its header')
            (Path(temp) / entry.filename).write_bytes(data)
        verify(Path(temp) / path.name, expected)
        (Path(temp) / path.name).rename(path)
        (Path(temp) / sidecar.name).rename(sidecar)


def validate(path):
    with zipfile.ZipFile(path) as archive:
        names = archive.namelist()
        if len(set(names)) != len(names) or not names:
            raise ValueError('Empty ZIP or duplicate entries')
        for name in names:
            parts = PurePosixPath(name).parts
            if not parts or name.startswith('/') or '\\' in name or ':' in name or '..' in parts:
                raise ValueError(f'Unsafe archive path: {name}')
            if any(part in ('test', 'tests', 'vendor', '.git', 'src') for part in parts):
                raise ValueError(f'Development content in package: {name}')
        if archive.testzip() is not None:
            raise ValueError('Invalid ZIP CRC')
        descriptors = []
        for name in names:
            if name.endswith('.jar'):
                with zipfile.ZipFile(io.BytesIO(archive.read(name))) as jar:
                    if 'META-INF/plugin.xml' in jar.namelist():
                        descriptors.append(ET.fromstring(jar.read('META-INF/plugin.xml')))
        plugins = [d for d in descriptors if d.findtext('id') == 'dev.websign.sillbeam']
        if len(plugins) != 1 or not plugins[0].findtext('version') or not any(d.text == 'com.jetbrains.php' for d in plugins[0].findall('depends')):
            raise ValueError('Missing/ambiguous Sillbeam descriptor, version or PHP dependency')
        print(f'Validated {path.name}: {plugins[0].findtext("version")}')


def reports(root):
    files = list(root.glob('TEST-*.xml'))
    if not files:
        raise ValueError(f'No JUnit reports: {root}')
    count = 0
    for path in files:
        suite = ET.parse(path).getroot()
        if any(int(suite.get(key, '0')) for key in ('failures', 'errors', 'skipped')) or list(suite.iter('skipped')) or list(suite.iter('failure')) or list(suite.iter('error')):
            raise ValueError(f'Failed or skipped tests: {path}')
        count += int(suite.get('tests', '0'))
    if not count:
        raise ValueError('No executed tests')
    print(f'{count} tests, zero failures/errors/skips')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('mode', choices=['record', 'verify', 'validate', 'reports', 'unpack'])
    parser.add_argument('path', type=Path)
    parser.add_argument('--download', type=Path)
    args = parser.parse_args()
    if args.mode == 'record':
        validate(args.path)
        digest = record(args.path)
        print(digest)
        if os.environ.get('GITHUB_OUTPUT'):
            with open(os.environ['GITHUB_OUTPUT'], 'a', encoding='utf-8') as output:
                output.write(f'sha256={digest}\n')
    elif args.mode == 'verify':
        verify(args.path, os.environ.get('EXPECTED_ZIP_SHA256'))
    elif args.mode == 'unpack':
        if not args.download:
            parser.error('unpack requires --download')
        unpack_candidate(args.download, args.path, os.environ.get('EXPECTED_ZIP_SHA256'))
    elif args.mode == 'reports':
        reports(args.path)
    else:
        validate(args.path)
