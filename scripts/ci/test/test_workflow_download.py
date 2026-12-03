import io
from pathlib import Path
import runpy
import unittest
from unittest.mock import patch
from urllib.error import HTTPError
from urllib.parse import urlsplit


SCRIPT = Path(__file__).resolve().parents[1] / 'check-workflow.py'
ASSET = 'https://github.com/rhysd/actionlint/releases/download/v1.7.8/actionlint_1.7.8_linux_amd64.tar.gz'


class WorkflowDownloadTest(unittest.TestCase):
    @patch('time.sleep')
    def test_expired_redirect_gets_fresh_request_and_still_checks_digest(self, _sleep):
        requests = []

        def download(request, **_kwargs):
            url = request if isinstance(request, str) else request.full_url
            requests.append(url)
            if len(requests) == 1:
                raise HTTPError(url, 618, 'jwt:expired', {}, io.BytesIO())
            return io.BytesIO(b'untrusted archive')

        with patch('urllib.request.urlopen', side_effect=download):
            with self.assertRaisesRegex(ValueError, 'actionlint checksum mismatch'):
                runpy.run_path(str(SCRIPT), run_name='__main__')

        self.assertEqual(2, len(requests))
        self.assertNotEqual(requests[0], requests[1])
        for url in requests:
            parsed = urlsplit(url)
            self.assertEqual(ASSET, parsed._replace(query='').geturl())
            self.assertTrue(parsed.query, 'Each attempt must bypass the expired redirect cache')

    @patch('time.sleep')
    def test_persistent_expired_redirect_stops_after_bounded_attempts(self, _sleep):
        with patch('urllib.request.urlopen', side_effect=HTTPError(ASSET, 618, 'jwt:expired', {}, io.BytesIO())) as download:
            with self.assertRaises(HTTPError) as error:
                runpy.run_path(str(SCRIPT), run_name='__main__')
        self.assertEqual(618, error.exception.code)
        self.assertEqual(3, download.call_count)

    def test_permission_error_is_not_retried_or_suppressed(self):
        with patch('urllib.request.urlopen', side_effect=HTTPError(ASSET, 403, 'Forbidden', {}, io.BytesIO())) as download:
            with self.assertRaises(HTTPError) as error:
                runpy.run_path(str(SCRIPT), run_name='__main__')
        self.assertEqual(403, error.exception.code)
        self.assertEqual(1, download.call_count)
