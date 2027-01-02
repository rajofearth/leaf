#!/usr/bin/env python3
"""Bounded, offline APK packaging/reproducibility checks; no signing or downloads."""
import argparse
from collections import Counter
import hashlib
import json
from pathlib import Path
import sys
import zipfile

EPOCH = (1980, 1, 1, 0, 0, 0)
NATIVE = ('libleafcsv.so', 'libleafcsv_core.so', 'libleafpdf.so', 'libpdfium.so')
PREFIX = 'lib/arm64-v8a/'
PDF_NOTICE = 'assets/licenses/pdfium/'
MAX_APK = 64 * 1024 * 1024
MAX_ENTRY = 32 * 1024 * 1024
LOCK_DIR = Path(__file__).resolve().parents[1] / 'experiments/pdfium/source-lock'


def checked_infos(archive):
    infos = archive.infolist()
    if len(infos) > 4096 or sum(x.file_size for x in infos) > MAX_APK:
        raise ValueError('APK exceeds preflight bounds')
    names = set()
    for x in infos:
        if (x.filename in names or x.filename.startswith('/') or '\\' in x.filename
                or '..' in x.filename.split('/') or x.file_size > MAX_ENTRY
                or x.compress_type not in (zipfile.ZIP_STORED, zipfile.ZIP_DEFLATED)):
            raise ValueError(f'unsupported APK entry: {x.filename}')
        names.add(x.filename)
    if archive.testzip() is not None:
        raise ValueError('bad ZIP CRC')
    return infos


def sha(data):
    return hashlib.sha256(data).hexdigest()


def archive_sha(path):
    if path.stat().st_size > MAX_APK:
        raise ValueError('APK too large for bounded preflight')
    with path.open('rb') as f:
        return hashlib.file_digest(f, 'sha256').hexdigest()


def canonical_info(name, method):
    info = zipfile.ZipInfo(name, EPOCH)
    info.create_system = 3
    info.external_attr = ((0o40755 if name.endswith('/') else 0o100644) << 16)
    if name.endswith('/'):
        info.external_attr |= 0x10
    info.compress_type = method
    return info


def assemble(base, dex_dir, native_dir, pdfium_dir, output):
    """Deterministically assemble an unsigned, unaligned APK from fixed input bytes."""
    if output.exists():
        raise ValueError('refusing to overwrite existing output')
    archive_sha(base)
    with zipfile.ZipFile(base) as src:
        infos = checked_infos(src)
        files = {}
        for x in infos:
            if (x.filename.startswith(('lib/', 'META-INF/'))
                    or x.filename.startswith('classes') and x.filename.endswith('.dex')):
                raise ValueError('resource-only aapt2 base expected')
            files[x.filename] = (x.compress_type, src.read(x.filename))
        for dex in sorted(dex_dir.glob('classes*.dex')):
            if dex.stat().st_size > MAX_ENTRY:
                raise ValueError('DEX too large')
            files[dex.name] = (zipfile.ZIP_DEFLATED, dex.read_bytes())
        if 'classes.dex' not in files:
            raise ValueError('missing primary classes.dex')
        for name in NATIVE:
            path = (pdfium_dir / 'lib' if name == 'libpdfium.so' else native_dir) / name
            if path.stat().st_size > MAX_ENTRY:
                raise ValueError('native library too large')
            files[PREFIX + name] = (zipfile.ZIP_STORED, path.read_bytes())
    if sum(len(data) for _, data in files.values()) > MAX_APK:
        raise ValueError('assembled payload too large')
    with zipfile.ZipFile(output, 'x') as dst:
        for name, (method, data) in sorted(files.items()):
            dst.writestr(canonical_info(name, method), data, compress_type=method, compresslevel=9)
    with zipfile.ZipFile(output) as dst:
        checked_infos(dst)
        assert set(dst.namelist()) == set(files)
        assert all(dst.read(name) == data and dst.getinfo(name).compress_type == method
                   for name, (method, data) in files.items())
    return archive_sha(output)


def inspect(path):
    digest = archive_sha(path)
    with zipfile.ZipFile(path) as z:
        infos = checked_infos(z)
        groups = Counter(x.date_time for x in infos)
        entries = {x.filename: {'sha256': sha(z.read(x.filename)), 'bytes': x.file_size,
                   'compression': x.compress_type, 'mtime': list(x.date_time),
                   'external_attr': x.external_attr, 'creator': x.create_system,
                   'extra_sha256': sha(x.extra), 'comment_sha256': sha(x.comment)} for x in infos}
        native = {n: v for n, v in entries.items() if n.startswith('lib/')}
        source = {n: z.read(PDF_NOTICE + n) for n in ('args.gn', 'VERSION', 'revinfo.json')}
        source_lock_matches = all(data == (LOCK_DIR / n).read_bytes() for n, data in source.items())
        return {'sha256': digest, 'bytes': path.stat().st_size, 'entries': entries,
                'entry_order': list(entries), 'timestamp_groups':
                [{'mtime': list(t), 'count': c} for t, c in sorted(groups.items())],
                'all_timestamps_canonical': all(t == EPOCH for t in groups),
                'native_payload_matches': set(native) == {PREFIX + n for n in NATIVE}
                    and all(v['compression'] == zipfile.ZIP_STORED for v in native.values()),
                'pdfium_source_lock_matches_v0182': source_lock_matches,
                'pdfium_license_file_present': PDF_NOTICE + 'LICENSE' in entries,
                'notice_count': sum(n.startswith('assets/licenses/') for n in entries)}


def compare(a, b):
    """Raw SHA is the gate. Payload equality helps diagnose, never substitutes for it."""
    x, y = inspect(a), inspect(b)
    ae, be = x['entries'], y['entries']
    shared = ae.keys() & be.keys()
    return {'raw_sha256_equal': x['sha256'] == y['sha256'],
            'only_a': sorted(ae.keys() - be.keys()), 'only_b': sorted(be.keys() - ae.keys()),
            'content_different': sorted(n for n in shared if ae[n]['sha256'] != be[n]['sha256']),
            'metadata_different': sorted(n for n in shared if any(ae[n][k] != be[n][k]
                                         for k in ('compression', 'mtime', 'external_attr', 'creator',
                                                   'extra_sha256', 'comment_sha256'))),
            'entry_order_equal': x['entry_order'] == y['entry_order']}


def main():
    p = argparse.ArgumentParser(description=__doc__)
    sub = p.add_subparsers(dest='command', required=True)
    a = sub.add_parser('assemble', help='candidate-only, unaligned and unsigned')
    for n in ('base', 'dex_dir', 'native_dir', 'pdfium_dir', 'output'):
        a.add_argument(n, type=Path)
    a = sub.add_parser('audit', help='read-only inspection; no signature verification')
    a.add_argument('apk', type=Path)
    a.add_argument('--expected-sha256')
    a.add_argument('--require-canonical', action='store_true')
    a = sub.add_parser('compare', help='two independently produced unsigned APKs')
    a.add_argument('a', type=Path)
    a.add_argument('b', type=Path)
    args = p.parse_args()
    if args.command == 'assemble':
        print(assemble(args.base, args.dex_dir, args.native_dir, args.pdfium_dir, args.output))
        return 0
    if args.command == 'compare':
        result = compare(args.a, args.b)
        print(json.dumps(result, indent=2))
        return 0 if result['raw_sha256_equal'] else 1
    result = inspect(args.apk)
    # Keep diagnostics concise; inspect() exposes the detailed entries to tests and compare().
    summary = {k: v for k, v in result.items() if k not in ('entries', 'entry_order')}
    print(json.dumps(summary, indent=2))
    return 0 if (result['native_payload_matches'] and result['pdfium_source_lock_matches_v0182']
                 and result['pdfium_license_file_present']
                 and (not args.expected_sha256 or args.expected_sha256 == result['sha256'])
                 and (not args.require_canonical or result['all_timestamps_canonical'])) else 1


if __name__ == '__main__':
    try:
        sys.exit(main())
    except (ValueError, OSError, KeyError, zipfile.BadZipFile) as e:
        print(f'preflight blocked: {e}', file=sys.stderr)
        sys.exit(2)
