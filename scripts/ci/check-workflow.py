"""Run pinned actionlint on Linux, verifying its release archive before execution."""
import hashlib
import io
from pathlib import Path
import platform
import subprocess
import tarfile
import urllib.request

if platform.system() != 'Linux' or platform.machine() != 'x86_64':
    raise RuntimeError('Run the workflow linter on Linux x86_64')
url = 'https://github.com/rhysd/actionlint/releases/download/v1.7.7/actionlint_1.7.7_linux_amd64.tar.gz'
with urllib.request.urlopen(url, timeout=60) as response:
    data = response.read()
if hashlib.sha256(data).hexdigest() != '023070a287cd8cccd71515fedc843f1985bf96c436b7effaecce67290e7e0757':
    raise ValueError('actionlint checksum mismatch')
output = Path('build/ci-tools/actionlint')
output.parent.mkdir(parents=True, exist_ok=True)
with tarfile.open(fileobj=io.BytesIO(data), mode='r:gz') as archive:
    output.write_bytes(archive.extractfile('actionlint').read())
output.chmod(0o755)
subprocess.run([str(output), '-color', '.github/workflows/release-check.yml'], check=True)
