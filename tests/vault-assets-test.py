#!/usr/bin/env python3
"""Check that a representative indexed source can actually be read from its bundle."""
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
with tarfile.open(root / project['bundle'], 'r|xz') as archive:
    for member in archive:
        if member.name == wanted:
            assert member.isfile() and member.size == entry['size']
            assert member.offset_data < 128 * 1024 * 1024
            assert archive.extractfile(member).read().decode('utf-8').strip()
            break
    else:
        raise AssertionError('indexed source missing from bundle')
print('Vault index and representative bundle source verified')
