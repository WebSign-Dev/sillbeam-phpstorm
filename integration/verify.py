#!/usr/bin/env python3
"""Real Core 0.3.0 CLI round trip. Never changes the external package."""
import argparse
import json
import pathlib
import subprocess
import time

ROOT = pathlib.Path(__file__).resolve().parent
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--app', type=pathlib.Path, default=ROOT / 'app')
parser.add_argument('--output', type=pathlib.Path, help='Write generated evidence outside tracked test resources')
args = parser.parse_args()
APP = args.app.resolve()
REPORTS = args.output.resolve() / 'reports' if args.output else ROOT.parent / 'src/test/resources/reports'
CLI = args.output.resolve() / 'cli' if args.output else ROOT.parent / 'src/test/resources/cli'
MEASUREMENTS = args.output.resolve() / 'measurements.json' if args.output else ROOT / 'measurements.json'
A = APP / 'src/Module/A/AModule.php'
B = APP / 'src/Module/B/BModule.php'
CONSUMER = APP / 'src/Module/A/Consumer.php'
CONFIG = APP / 'config/packages/sillbeam.yaml'
ORIGINALS = {p: p.read_text() if p.exists() else None for p in (A, B, CONSUMER, CONFIG)}
measurements = {}


def run(name, code, rule=None):
    started = time.monotonic()
    result = subprocess.run(['php', 'bin/console', 'sillbeam:architecture', '--format=json'], cwd=APP, capture_output=True, text=True, timeout=30)
    ms = round((time.monotonic() - started) * 1000, 1)
    data = json.loads(result.stdout)
    assert result.returncode == code, (name, result.stdout, result.stderr)
    assert data['schema_version'] == 1
    if rule:
        assert rule in [f['rule'] for f in data['findings']], (name, data)
    else:
        assert not data['findings'], data
    if name == 'violations':
        finding = next(f for f in data['findings'] if f['rule'] == rule)
        assert pathlib.Path(finding['context']['file']).resolve() == CONSUMER
        assert finding['context']['line'] == 4
    REPORTS.mkdir(parents=True, exist_ok=True)
    (REPORTS / (name + '.json')).write_text(result.stdout.replace(str(APP), '__PROJECT__'))
    original = subprocess.run(['php', 'bin/console', 'sillbeam:architecture', '--all', '--no-ansi'], cwd=APP, capture_output=True, text=True, timeout=30)
    assert original.returncode == code, (name, original.stdout, original.stderr)
    assert '\x1b' not in original.stdout
    CLI.mkdir(parents=True, exist_ok=True)
    (CLI / (name + '.txt')).write_text(original.stdout.replace(str(APP), '__PROJECT__'))
    if name == 'related':
        assert '2 findings · 1 diagnosis' in original.stdout, original.stdout
    if name == 'multiple':
        assert '3 findings · 2 diagnoses' in original.stdout, original.stdout
        assert 'DIAGNOSIS OVERVIEW' in original.stdout
        selected = subprocess.run(['php', 'bin/console', 'sillbeam:architecture', '--issue=2', '--no-ansi'], cwd=APP, capture_output=True, text=True, timeout=30)
        assert selected.returncode == code
        (CLI / 'multiple-issue2.txt').write_text(selected.stdout.replace(str(APP), '__PROJECT__'))
    measurements[name] = {'exit': code, 'ms': ms, 'rules': [f['rule'] for f in data['findings']]}
    print(name, measurements[name])


try:
    run('valid', 0)
    CONSUMER.write_text('<?php\nnamespace App\\Module\\A;\nfinal class Consumer {\n    public function make(): \\App\\Module\\B\\Target { return new \\App\\Module\\B\\Target(); }\n}\n')
    run('violations', 1, 'code.undeclared_dependency')
    single = CONSUMER.read_text()
    related = single.replace('\n}', '\n    public function second(): \\App\\Module\\B\\Target { return new \\App\\Module\\B\\Target(); }\n}')
    CONSUMER.write_text(related)
    run('related', 1, 'code.undeclared_dependency')
    CONSUMER.write_text(related.replace('\n}', '\n    public function missing(): \\App\\Missing\\Unknown {}\n}'))
    run('multiple', 1, 'code.unknown_class')
    CONSUMER.write_text(single)
    A.write_text(ORIGINALS[A].replace('SillbeamModule]', 'SillbeamModule(dependencies: [\\App\\Module\\B\\BModule::class])]'))
    run('corrected', 0)
    A.write_text(ORIGINALS[A])
    CONFIG.write_text('sillbeam:\n    modules:\n        b: {enabled: false}\n')
    run('inactive', 1, 'code.inactive')
    CONFIG.unlink()
    private_dir = APP / 'src/Project/Shop/Module/Hidden'
    private_dir.mkdir(parents=True, exist_ok=True)
    project_file = APP / 'src/Project/Shop/ShopProject.php'
    hidden = private_dir / 'HiddenModule.php'
    target = private_dir / 'Secret.php'
    extra = {
        project_file: '<?php namespace App\\Project\\Shop; #[\\Sillbeam\\Core\\Project\\Attribute\\SillbeamProject(modules: [\\App\\Module\\A\\AModule::class, \\App\\Project\\Shop\\Module\\Hidden\\HiddenModule::class])] final class ShopProject {}',
        hidden: '<?php namespace App\\Project\\Shop\\Module\\Hidden; #[\\Sillbeam\\Core\\Module\\Attribute\\SillbeamModule] final class HiddenModule {}',
        target: '<?php namespace App\\Project\\Shop\\Module\\Hidden; final class Secret {}',
    }
    try:
        for path, text in extra.items(): path.write_text(text)
        CONFIG.write_text('sillbeam:\n    projects:\n        shop: {hosts: [shop.test]}\n')
        CONSUMER.write_text('<?php namespace App\\Module\\A; final class Consumer { public function make(): \\App\\Project\\Shop\\Module\\Hidden\\Secret {} }')
        run('private', 1, 'code.private')
    finally:
        for path in extra: path.unlink(missing_ok=True)
        CONFIG.unlink(missing_ok=True)
    CONFIG.write_text('sillbeam: {unknown_option: true}\n')
    run('unavailable-config', 2, 'report.execution')
    CONFIG.unlink()
    CONSUMER.write_text('<?php\nnamespace App\\Module\\A;\nfinal class Consumer { public function make(): \\App\\Missing\\Unknown {} }\n')
    run('unknown', 1, 'code.unknown_class')
    CONSUMER.write_text(ORIGINALS[CONSUMER])
    A.write_text(ORIGINALS[A].replace('SillbeamModule]', 'SillbeamModule(dependencies: [\\App\\Module\\B\\BModule::class])]'))
    B.write_text(ORIGINALS[B].replace('SillbeamModule]', 'SillbeamModule(dependencies: [\\App\\Module\\A\\AModule::class])]'))
    run('cycle', 1, 'dependency.cycle')
    A.write_text(ORIGINALS[A]); B.write_text(ORIGINALS[B])
    CONSUMER.write_text('<?php class {')
    run('incomplete', 2, 'source.parse')
finally:
    for p, original in ORIGINALS.items():
        if original is None:
            p.unlink(missing_ok=True)
        else:
            p.write_text(original)
MEASUREMENTS.write_text(json.dumps(measurements, indent=2) + '\n')
