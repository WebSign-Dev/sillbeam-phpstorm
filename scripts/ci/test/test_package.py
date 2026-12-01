import hashlib
import importlib.util
import pathlib
import tempfile
import unittest
import zipfile

spec = importlib.util.spec_from_file_location('package', pathlib.Path(__file__).parents[1] / 'package.py')
package = importlib.util.module_from_spec(spec)
spec.loader.exec_module(package)


class PackageTest(unittest.TestCase):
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
