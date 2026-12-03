"""Run pinned actionlint on Linux, verifying its release archive before execution."""
import hashlib
import io
from pathlib import Path
import platform
import subprocess
import sys
import tarfile
import time
import urllib.error
import urllib.request

if platform.system() != 'Linux' or platform.machine() != 'x86_64':
    raise RuntimeError('Run the workflow linter on Linux x86_64')
url = 'https://github.com/rhysd/actionlint/releases/download/v1.7.8/actionlint_1.7.8_linux_amd64.tar.gz'
for attempt in range(3):
    # Release redirects contain expiring JWTs. Fetch a fresh redirect on every
    # attempt instead of reusing a cached, already expired asset URL.
    request = urllib.request.Request(
        f'{url}?ci={time.time_ns()}',
        headers={'Cache-Control': 'no-cache', 'User-Agent': 'Sillbeam-CI'},
    )
    try:
        with urllib.request.urlopen(request, timeout=60) as response:
            data = response.read()
        break
    except urllib.error.HTTPError as error:
        if error.code != 618 or attempt == 2:
            raise
        error.close()
        print('Expired GitHub release redirect (HTTP 618); retrying download.', file=sys.stderr)
        time.sleep(attempt + 1)
if hashlib.sha256(data).hexdigest() != 'be92c2652ab7b6d08425428797ceabeb16e31a781c07bc388456b4e592f3e36a':
    raise ValueError('actionlint checksum mismatch')
output = Path('build/ci-tools/actionlint')
output.parent.mkdir(parents=True, exist_ok=True)
with tarfile.open(fileobj=io.BytesIO(data), mode='r:gz') as archive:
    output.write_bytes(archive.extractfile('actionlint').read())
output.chmod(0o755)
subprocess.run([str(output), '-color', '.github/workflows/release-check.yml'], check=True)
