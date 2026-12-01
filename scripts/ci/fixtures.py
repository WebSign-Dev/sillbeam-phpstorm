"""Install isolated, locked Core fixtures; never mutate integration/app."""
import json
from pathlib import Path
import shutil
import subprocess

ROOT = Path(__file__).resolve().parents[2]
COMPOSER = shutil.which('composer')
if not COMPOSER:
    raise RuntimeError('Composer is required')
PINS = {'legacy': ('v0.3.0', '5a6694c5a06fb78adc08ab61215922e953a9368d'),
        'live': ('dev-dev-v0.4.x', '522511fc4e68a6f163cca72a53c47f35cf3a493c')}
for name, (version, revision) in PINS.items():
    target = ROOT / 'build/ci-fixtures' / name
    if target.exists():
        shutil.rmtree(target)
    shutil.copytree(ROOT / 'ci/fixture-template', target)
    for file in ('composer.json', 'composer.lock'):
        shutil.copyfile(ROOT / 'ci/fixtures' / name / file, target / file)
    lock = json.loads((target / 'composer.lock').read_text())
    core = next(p for p in lock['packages'] if p['name'] == 'websign-dev/sillbeam-core')
    if (core['version'], core['source']['reference']) != (version, revision):
        raise ValueError(f'Unexpected Core lock for {name}')
    subprocess.run([COMPOSER, 'validate', '--strict', '--no-check-publish'], cwd=target, check=True)
    subprocess.run([COMPOSER, 'install', '--no-interaction', '--prefer-dist', '--no-progress'], cwd=target, check=True)
    subprocess.run([COMPOSER, 'check-platform-reqs'], cwd=target, check=True)
    installed = json.loads((target / 'vendor/composer/installed.json').read_text())['packages']
    actual = next(p for p in installed if p['name'] == core['name'])
    if actual['version'] != version or actual['source']['reference'] != revision:
        raise ValueError(f'Installed Core differs from lock: {name}')
    print(f'{name}: {version}@{revision}', flush=True)
