import hashlib
import importlib.util
import pathlib
import stat
import tempfile
import unittest
import zipfile
from unittest.mock import patch

spec = importlib.util.spec_from_file_location('package', pathlib.Path(__file__).parents[1] / 'package.py')
package = importlib.util.module_from_spec(spec)
spec.loader.exec_module(package)


class PackageTest(unittest.TestCase):
    def test_artifact_unpack_accepts_only_the_verified_pair(self):
        with tempfile.TemporaryDirectory() as directory:
            root = pathlib.Path(directory)
            download = root / 'download'
            download.mkdir()
            archive_path = download / 'artifact'
            path = root / 'output' / 'plugin.zip'
            content = b'candidate'
            digest = hashlib.sha256(content).hexdigest()
            sidecar = f'{digest}  {path.name}\n'.encode()

            def write_artifact(entries):
                with zipfile.ZipFile(archive_path, 'w', compression=zipfile.ZIP_DEFLATED) as archive:
                    for name, mode, data in entries:
                        entry = zipfile.ZipInfo(name)
                        entry.create_system = 3
                        entry.external_attr = (mode | 0o644) << 16
                        archive.writestr(entry, data)

            pair = [(path.name, stat.S_IFREG, content), (path.name + '.sha256', stat.S_IFREG, sidecar)]
            for entries in (
                pair[:1],
                pair + [('extra', stat.S_IFREG, b'extra')],
                [('../plugin.zip', stat.S_IFREG, content), pair[1]],
                [(path.name, stat.S_IFLNK, b'elsewhere'), pair[1]],
                [(path.name, stat.S_IFDIR, content), pair[1]],
                [(path.name, stat.S_IFREG, b'altered'), pair[1]],
                [pair[0], (path.name + '.sha256', stat.S_IFREG, sidecar + b'extra')],
            ):
                with self.subTest(entries=entries):
                    write_artifact(entries)
                    with self.assertRaises(ValueError):
                        package.unpack_candidate(download, path, digest)
                    self.assertFalse(path.exists())

            with self.assertWarns(UserWarning):
                write_artifact([pair[0], pair[0]])
            with self.assertRaisesRegex(ValueError, 'exactly'):
                package.unpack_candidate(download, path, digest)

            write_artifact(pair)
            with patch.object(package, 'MAX_CANDIDATE_BYTES', len(content) - 1):
                with self.assertRaisesRegex(ValueError, 'size limit'):
                    package.unpack_candidate(download, path, digest)
            with patch.object(package, 'MAX_ARTIFACT_BYTES', 1):
                with self.assertRaisesRegex(ValueError, 'size limit'):
                    package.unpack_candidate(download, path, digest)
            with self.assertRaisesRegex(ValueError, 'upstream'):
                package.unpack_candidate(download, path, '0' * 64)
            package.unpack_candidate(download, path, digest)
            self.assertEqual(path.read_bytes(), content)
            self.assertEqual(path.with_suffix('.zip.sha256').read_bytes(), sidecar)
            with self.assertRaisesRegex(ValueError, 'empty directory'):
                package.unpack_candidate(download, path, digest)

    def test_digest_rejects_modified_candidate_and_sidecar(self):
        with tempfile.TemporaryDirectory() as directory:
            path = pathlib.Path(directory) / 'plugin.zip'
            path.write_bytes(b'candidate')
            digest = package.record(path)
            self.assertEqual(hashlib.sha256(b'candidate').hexdigest(), digest)
            package.verify(path, digest)
            path.write_bytes(b'tampered')
            with self.assertRaises(ValueError):
                package.verify(path, digest)
            package.record(path)
            with self.assertRaises(ValueError):
                package.verify(path, digest)

    def test_archive_rejects_traversal_and_missing_plugin(self):
        with tempfile.TemporaryDirectory() as directory:
            path = pathlib.Path(directory) / 'plugin.zip'
            for name in ('../escape', 'plugin/readme.txt'):
                with zipfile.ZipFile(path, 'w') as archive:
                    archive.writestr(name, 'invalid')
                with self.assertRaises(ValueError):
                    package.validate(path)

    def test_report_gate_rejects_empty_failed_and_skipped_tests(self):
        with tempfile.TemporaryDirectory() as directory:
            root = pathlib.Path(directory)
            for xml in ('<testsuite tests="0"/>', '<testsuite tests="1" failures="1"/>',
                        '<testsuite tests="1"><testcase><skipped/></testcase></testsuite>'):
                (root / 'TEST-example.xml').write_text(xml)
                with self.assertRaises(ValueError):
                    package.reports(root)
            (root / 'TEST-example.xml').write_text('<testsuite tests="1"><testcase name="real"/></testsuite>')
            package.reports(root)
