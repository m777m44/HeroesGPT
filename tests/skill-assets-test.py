#!/usr/bin/env python3
"""Verify the skill references actually exist and fit the runtime's bounds."""
import json
import pathlib
import tarfile

root = pathlib.Path(__file__).resolve().parent.parent
index = json.loads((root / 'app/src/main/assets/titan/skills-index.json').read_text())
assert len(index) > 1000
assert len({x['name'] for x in index}) == len(index)
with tarfile.open(root / 'app/src/main/assets/repos/titan-bundle.tar.xz', 'r:xz') as tar:
    members = {m.name: m for m in tar if m.isfile()}
    for skill in index:
        member = members.get(skill['path'])
        assert member is not None, skill['path']
        assert member.size == skill['size'], skill['name']
        assert 0 < member.size <= 128 * 1024, skill['name']
for name in ('frontend-design', 'design-brief', 'design-review', 'apple-hig', 'color-expert'):
    assert (root / f'app/src/main/assets/open-design/skills/{name}.md').stat().st_size > 100
assert (root / 'app/src/main/assets/open-design/LICENSE').exists()
assert (root / 'app/src/main/assets/open-design/skills/frontend-design-LICENSE.txt').exists()
print(f'Verified {len(index)} indexed skill references and five Open Design references')
