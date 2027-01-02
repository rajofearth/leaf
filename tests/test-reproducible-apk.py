#!/usr/bin/env python3
"""No-network packaging tests; illustrative inputs, optionally exact release payload corpus."""
import argparse
import importlib.util
import os
from pathlib import Path
import tempfile
import unittest
import zipfile

ROOT = Path(__file__).resolve().parents[1]
spec = importlib.util.spec_from_file_location('reproducible_apk', ROOT / 'tools/reproducible-apk.py')
mod = importlib.util.module_from_spec(spec)
spec.loader.exec_module(mod)


def inputs(root, base_entries, payload, variant, changed=False):
    root.mkdir()
    base, dex, native, pdfium = root / 'base.apk', root / 'dex', root / 'native', root / 'pdfium'
    for path in (dex, native, pdfium / 'lib'):
        path.mkdir(parents=True)
    if variant:
        base_entries = list(reversed(base_entries))
    with zipfile.ZipFile(base, 'x') as z:
        for name, data, method in base_entries:
            entry = zipfile.ZipInfo(name, (2027 if variant else 2026, 1, 2, 3, 4, 6))
            entry.external_attr = ((0o100600 if variant else 0o100644) << 16)
            z.writestr(entry, data, compress_type=method)
    for name, data in payload:
        parent = dex if name.endswith('.dex') else (pdfium / 'lib' if name == 'libpdfium.so' else native)
        path = parent / name
        path.write_bytes(data + (b'change' if changed and name == 'classes.dex' else b''))
        os.chmod(path, 0o600 if variant else 0o644)
        os.utime(path, (1_800_000_000 if variant else 1_700_000_000,) * 2)
    return base, dex, native, pdfium


def corpus(reference=None):
    if reference:
        with zipfile.ZipFile(reference) as z:
            return [(x.filename, z.read(x.filename), x.compress_type) for x in mod.checked_infos(z)
                    if not x.filename.startswith(('lib/', 'META-INF/')) and not x.filename.endswith('.dex')], \
                   [(Path(x.filename).name, z.read(x.filename)) for x in z.infolist()
                    if x.filename.startswith('lib/') or x.filename.endswith('.dex')]
    base = [('AndroidManifest.xml', b'fixture only', zipfile.ZIP_STORED),
            ('res/drawable/a.xml', b'fixture resource', zipfile.ZIP_DEFLATED),
            (mod.PDF_NOTICE + 'LICENSE', b'fixture notice', zipfile.ZIP_DEFLATED)]
    for name in ('args.gn', 'VERSION', 'revinfo.json'):
        base.append((mod.PDF_NOTICE + name, (mod.LOCK_DIR / name).read_bytes(), zipfile.ZIP_DEFLATED))
    payload = [('classes.dex', b'fixture dex')] + [(name, b'fixture library ' + name.encode()) for name in mod.NATIVE]
    return base, payload


class Packaging(unittest.TestCase):
    def test_same_payload_is_bit_identical(self):
        self.do_identity(corpus())

    def do_identity(self, source):
        with tempfile.TemporaryDirectory() as d:
            root = Path(d)
            a, b = root / 'a.apk', root / 'b.apk'
            mod.assemble(*inputs(root / 'one', *source, False), a)
            mod.assemble(*inputs(root / 'two', *source, True), b)
            result = mod.compare(a, b)
            self.assertTrue(result['raw_sha256_equal'])
            self.assertEqual(result['content_different'], [])
            diag = mod.inspect(a)
            self.assertTrue(diag['all_timestamps_canonical'])
            self.assertTrue(diag['native_payload_matches'])
            self.assertTrue(diag['pdfium_source_lock_matches_v0182'])
            self.assertTrue(diag['pdfium_license_file_present'])
            print('Independent staging, identical unsigned/un-aligned packaging SHA-256:', diag['sha256'])

    def test_payload_change_is_detected(self):
        with tempfile.TemporaryDirectory() as d:
            root = Path(d)
            a, b = root / 'a.apk', root / 'b.apk'
            mod.assemble(*inputs(root / 'one', *corpus(), False), a)
            mod.assemble(*inputs(root / 'two', *corpus(), True, True), b)
            result = mod.compare(a, b)
            self.assertFalse(result['raw_sha256_equal'])
            self.assertEqual(result['content_different'], ['classes.dex'])

    def test_timestamp_drift_is_detected(self):
        with tempfile.TemporaryDirectory() as d:
            root = Path(d)
            a, b = root / 'a.apk', root / 'b.apk'
            mod.assemble(*inputs(root / 'one', *corpus(), False), a)
            with zipfile.ZipFile(a) as src, zipfile.ZipFile(b, 'x') as dst:
                for entry in src.infolist():
                    data = src.read(entry.filename)
                    if entry.filename == 'classes.dex':
                        entry.date_time = (2027, 1, 1, 0, 0, 0)
                    dst.writestr(entry, data)
            result = mod.compare(a, b)
            self.assertFalse(result['raw_sha256_equal'])
            self.assertEqual(result['content_different'], [])
            self.assertEqual(result['metadata_different'], ['classes.dex'])
            self.assertFalse(mod.inspect(b)['all_timestamps_canonical'])

    def test_non_resource_base_fails(self):
        with tempfile.TemporaryDirectory() as d:
            root = Path(d)
            base, payload = corpus()
            base.append(('lib/arm64-v8a/injected.so', b'bad', zipfile.ZIP_STORED))
            with self.assertRaisesRegex(ValueError, 'resource-only'):
                mod.assemble(*inputs(root / 'one', base, payload, False), root / 'a.apk')

    def test_existing_output_fails(self):
        with tempfile.TemporaryDirectory() as d:
            root = Path(d)
            a = root / 'a.apk'
            a.write_bytes(b'unchanged')
            with self.assertRaisesRegex(ValueError, 'overwrite'):
                mod.assemble(*inputs(root / 'one', *corpus(), False), a)
            self.assertEqual(a.read_bytes(), b'unchanged')


if __name__ == '__main__':
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('--reference', type=Path, help='use real APK entry bytes as a packaging-only input, never a source rebuild')
    args = p.parse_args()
    suite = unittest.defaultTestLoader.loadTestsFromTestCase(Packaging)
    if args.reference:
        def run_reference(self):
            self.do_identity(corpus(args.reference))
        suite.addTest(type('ReferenceCorpus', (Packaging,), {'runTest': run_reference})())
    result = unittest.TextTestRunner(verbosity=2).run(suite)
    raise SystemExit(0 if result.wasSuccessful() else 1)
