"""Generate an original VYRON icon using only the Python standard library."""

from __future__ import annotations

import math
import struct
import zlib
from pathlib import Path

SIZE = 256


def png_chunk(kind: bytes, payload: bytes) -> bytes:
    return (
        struct.pack(">I", len(payload))
        + kind
        + payload
        + struct.pack(">I", zlib.crc32(kind + payload) & 0xFFFFFFFF)
    )


def segment_distance(px: float, py: float, ax: float, ay: float, bx: float, by: float) -> float:
    vx, vy = bx - ax, by - ay
    length_sq = vx * vx + vy * vy
    t = max(0.0, min(1.0, ((px - ax) * vx + (py - ay) * vy) / length_sq))
    return math.hypot(px - (ax + t * vx), py - (ay + t * vy))


def pixel(x: int, y: int) -> tuple[int, int, int, int]:
    dx, dy = x - 127.5, y - 127.5
    if abs(dx) > 116 or abs(dy) > 116:
        return (0, 0, 0, 0)
    left = segment_distance(x, y, 76, 78, 126, 180)
    right = segment_distance(x, y, 126, 180, 180, 78)
    if min(left, right) <= 9:
        return (63, 220, 190, 255)
    if min(left, right) <= 14:
        return (22, 91, 105, 255)
    if math.hypot(x - 126, y - 180) <= 8:
        return (221, 249, 244, 255)
    return (10, 18, 36, 255)


def main() -> None:
    raw = bytearray()
    for y in range(SIZE):
        raw.append(0)
        for x in range(SIZE):
            raw.extend(pixel(x, y))
    png = (
        b"\x89PNG\r\n\x1a\n"
        + png_chunk(b"IHDR", struct.pack(">2I5B", SIZE, SIZE, 8, 6, 0, 0, 0))
        + png_chunk(b"IDAT", zlib.compress(bytes(raw), 9))
        + png_chunk(b"IEND", b"")
    )
    ico = struct.pack("<HHH", 0, 1, 1)
    ico += struct.pack("<BBBBHHII", 0, 0, 0, 0, 1, 32, len(png), 22)
    target = Path("assets/vyron.ico")
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_bytes(ico + png)


if __name__ == "__main__":
    main()
