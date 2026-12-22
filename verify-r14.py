"""Verify the source tree and, optionally, downloaded release files offline."""
import hashlib
import json
from pathlib import Path
import sys
from zipfile import ZipFile

root = Path(__file__).resolve().parent
frost = root / 'Frost-FX87'
platform = root / 'platform-fx87'
mobile = root / 'Frost-Remote-FX87'


def check(value, message):
    if not value:
        raise ValueError(str(message))


def check_manifest():
    manifest = json.loads((platform / 'frost-input.json').read_bytes())
    for name, parent in [('inputs', frost), ('staging_tools', frost / 'tools')]:
        for path, digest in manifest[name].items():
            check(hashlib.sha256((parent / path).read_bytes()).hexdigest() == digest, path)
        print(name, len(manifest[name]), 'OK')
    for fn in ('slot_editor.h', 'remote8.h', 'levels.h', 'chain_view.h'):
        check((frost / 'firmware/controller' / fn).read_bytes() ==
              (platform / 'firmwares/frost/nds32' / fn).read_bytes(), fn)
    catalog = (frost / 'web/effects.json').read_bytes()
    check(catalog == (mobile / 'assets/effects.json').read_bytes(), 'Android catalog')
    fx = json.loads(catalog)['effects']
    check(set(fx) == {str(i) for i in range(87)}, 'FX87 IDs')
    check([fx[str(i)]['short'] for i in range(68,73)] ==
          ['BP CH', 'BP FL', 'BP VIB', 'BP TR', 'BP DLY'], 'Black Pill IDs')
    print('Controller sources, catalogs and effect IDs OK')


def check_assets(folder):
    sums = (root / 'SHA256SUMS-R14').read_text(encoding='ascii').splitlines()
    for line in sums:
        digest, name = line.split('  ', 1)
        check(hashlib.sha256((folder / name).read_bytes()).hexdigest() == digest, name)
    sys.path.insert(0, str(platform / 'tools'))
    import gp5tool
    def sections(name):
        pairs, _ = gp5tool.inspect((folder / name).read_bytes())
        check(len(pairs) == len(dict(pairs)), 'duplicate section')
        return dict(pairs)
    full = sections('Frost-RU-FX87-R14-full-limin.bin')
    ctl = sections('Frost-RU-FX87-R14-controller-limin.bin')
    check(set(full) == {0x63, 0x67, 0x62}, 'full sections')
    check(set(ctl) == {0x62} and full[0x62] == ctl[0x62], 'controller mismatch')
    check(b'FX87 RU R14' in full[0x62], 'controller revision')
    with ZipFile(folder / 'Frost-Remote-1.2.1.apk') as apk:
        check(apk.testzip() is None, 'APK CRC')
        check('assets/ir2.bin' not in apk.namelist(), 'private IR bank in public APK')
        check(b'LIMIN' in apk.read('classes.dex'), 'LIMIN title')
        for p in (mobile / 'assets').iterdir():
            if p.is_file():
                check(apk.read('assets/' + p.name) == p.read_bytes(), p)
    print('SHA-256, FX87 R14 sections, controller, APK assets OK')


if __name__ == '__main__':
    check_manifest()
    if len(sys.argv) > 1:
        check_assets(Path(sys.argv[1]))
