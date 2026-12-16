#!/usr/bin/env python3
"""Decode *.b64 files back to their binary originals (fonts/icons/data).
Binaries are stored base64 in this repo because the push channel is text-only."""
import base64, pathlib, sys
root = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else '.')
for b64 in root.rglob('*.b64'):
    if 'obj' in b64.parts or 'bin' in b64.parts:
        continue
    dest = b64.with_suffix('')
    if not dest.exists():
        dest.write_bytes(base64.b64decode(b64.read_text()))
        print('decoded', dest)
