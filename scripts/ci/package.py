"""Fail-closed ZIP identity, content and JUnit report gates (standard library only)."""
import argparse
import hashlib
import io
import os
from pathlib import Path, PurePosixPath
import xml.etree.ElementTree as ET
import zipfile


def record(path):
    digest = hashlib.sha256(path.read_bytes()).hexdigest()
    path.with_suffix(path.suffix + '.sha256').write_text(f'{digest}  {path.name}\n', encoding='utf-8')
    return digest


def verify(path, expected):
    if not expected or len(expected) != 64:
        raise ValueError('Expected upstream SHA-256 is required')
    actual = hashlib.sha256(path.read_bytes()).hexdigest()
    if path.with_suffix(path.suffix + '.sha256').read_text(encoding='utf-8') != f'{actual}  {path.name}\n' or actual != expected:
        raise ValueError('Candidate ZIP/sidecar differs from upstream SHA-256')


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
    parser.add_argument('mode', choices=['record', 'verify', 'validate', 'reports'])
    parser.add_argument('path', type=Path)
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
    elif args.mode == 'reports':
        reports(args.path)
    else:
        validate(args.path)
