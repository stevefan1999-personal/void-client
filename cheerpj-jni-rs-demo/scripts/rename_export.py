#!/usr/bin/env python3
"""
Rewrites a single export name in a WASM module in place.
Used to rename `__indirect_function_table` to `tbl` so CheerpJ's
JNI loader recognises the function table — Browsercraft's
liblwjgl.so wasm and gl4es.wasm both export it under the bare
`tbl` name, and CheerpJ probably looks for that exact symbol.

usage: rename_export.py <wasm-path> <old-name> <new-name>
"""
import sys
from pathlib import Path


def read_uleb128(data: bytes, off: int) -> tuple[int, int]:
    result = 0
    shift = 0
    while True:
        byte = data[off]
        off += 1
        result |= (byte & 0x7F) << shift
        if byte & 0x80 == 0:
            return result, off
        shift += 7


def write_uleb128(value: int) -> bytes:
    out = bytearray()
    while True:
        byte = value & 0x7F
        value >>= 7
        if value:
            out.append(byte | 0x80)
        else:
            out.append(byte)
            return bytes(out)


def rewrite(wasm: bytes, old_name: bytes, new_name: bytes) -> bytes:
    if wasm[:4] != b"\x00asm":
        sys.exit(f"not a wasm file (magic={wasm[:4]!r})")

    # Walk sections to find Export (id=7).
    off = 8  # skip magic + version
    while off < len(wasm):
        section_id = wasm[off]
        off += 1
        section_size, off = read_uleb128(wasm, off)
        section_end = off + section_size
        if section_id != 7:
            off = section_end
            continue

        # Found Export section. Decode + replace.
        export_count, p = read_uleb128(wasm, off)
        body = bytearray()
        body += write_uleb128(export_count)
        for _ in range(export_count):
            name_len, p = read_uleb128(wasm, p)
            name = wasm[p : p + name_len]
            p += name_len
            kind = wasm[p]
            p += 1
            index, p = read_uleb128(wasm, p)
            if name == old_name:
                name = new_name
            body += write_uleb128(len(name))
            body += name
            body.append(kind)
            body += write_uleb128(index)

        new_section = (
            bytes([7])
            + write_uleb128(len(body))
            + bytes(body)
        )
        return wasm[: off - 1 - len(write_uleb128(section_size))] + new_section + wasm[section_end:]

    sys.exit("export section not found")


def main() -> None:
    if len(sys.argv) != 4:
        sys.exit(f"usage: {sys.argv[0]} <wasm-path> <old-name> <new-name>")
    path = Path(sys.argv[1])
    old = sys.argv[2].encode()
    new = sys.argv[3].encode()
    data = path.read_bytes()
    out = rewrite(data, old, new)
    path.write_bytes(out)
    print(f"[rename_export] {path}: {old.decode()} -> {new.decode()} ({len(data)} -> {len(out)} bytes)")


if __name__ == "__main__":
    main()
