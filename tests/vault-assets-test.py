#!/usr/bin/env python3
"""Vault layout: bundled vaults readable, externalized vaults present in vaults/ only.

v41.0.0 keeps titan + buddy bundles inside the APK and ships library, sanu7
and omega vaults outside it (downloaded on demand) to keep the APK small.
"""
import json
import pathlib
import tarfile

root = pathlib.Path('app/src/main/assets/repos')
index = json.loads((root / 'index.json').read_text(encoding='utf-8'))
wanted = 'Ai_Agents_Heroes/mahdi-agent-ai/templates/calculator/app.js'
match = [(p, f) for p in index['projects'] for f in p['files'] if f['path'] == wanted]
assert len(match) == 1
project, entry = match[0]
assert 0 < entry['size'] <= 12 * 1024

BUNDLED = {'titan-bundle.tar.xz', 'buddy-bundle.tar.xz'}
EXTERNAL = {'library-bundle.tar.xz', 'sanu7-bundle.tar.xz', 'omega-bundle.tar.xz'}

assert project['bundle'] in EXTERNAL, project['bundle']
repo_root = pathlib.Path(__file__).resolve().parent.parent
with tarfile.open(repo_root / 'vaults' / project['bundle'], 'r|xz') as archive:
    for member in archive:
        if member.name == wanted:
            assert member.isfile() and member.size == entry['size']
            assert member.offset_data < 128 * 1024 * 1024
            assert archive.extractfile(member).read().decode('utf-8').strip()
            break
    else:
        raise AssertionError('indexed source missing from external vault')

present = {p.name for p in root.glob('*-bundle.tar.xz')}
assert present == BUNDLED, f'assets must hold exactly the bundled vaults, found {present}'
vaults = {p.name for p in (repo_root / 'vaults').glob('*-bundle.tar.xz')}
assert EXTERNAL <= vaults, f'external vaults missing from vaults/: {EXTERNAL - vaults}'
assert not (BUNDLED & vaults), 'bundled vaults must not be duplicated in vaults/'
print(f'Vault index verified; {sorted(BUNDLED)} bundled, {sorted(EXTERNAL)} external in vaults/')
