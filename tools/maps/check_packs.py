"""Verify local World Map Plus map packs before packing. No network access."""
from hashlib import sha256
from pathlib import Path
import json
import sys
if len(sys.argv) != 2:
    raise SystemExit("Usage: python3 tools/maps/check_packs.py packs")
packs = Path(sys.argv[1])
manifest = json.loads(Path(__file__).with_name('manifest.json').read_text())['packs']
files = {p.name: p for p in packs.glob("*.zip")}
if set(files) != {row['name'] for row in manifest}:
    raise SystemExit("ZIP filenames differ from the manifest")
for row in manifest:
    path = files[row['name']]
    if path.stat().st_size != row['size'] or sha256(path.read_bytes()).hexdigest() != row['sha256']:
        raise SystemExit("Size or digest mismatch for " + path.name)
print(f"Verified {len(files)} map packs.")
