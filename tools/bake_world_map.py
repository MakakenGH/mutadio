#!/usr/bin/env python3
"""Bake the Mutadio world-dot asset from Natural Earth 110m land polygons.

The output is a compact, deterministic bit field:

    "MWD1" | uint16 LE width (720) | uint16 LE height (360) | bits

Each bit is one half-degree cell in equirectangular space, row-major from
north to south. Bit ``y * width + x`` is stored in ``bits[y * width + x]``'s
``1 << (index % 8)`` (least-significant bit first). A set bit means land.

Only the Python standard library is used. Polygons are filled with an
even-odd scanline over all their rings, so holes fall out naturally. The
asset deliberately over-represents Antarctica: every cell in the polar band
counts, not only the visible coastline.

Source data: Natural Earth 1:110m land, public domain
(https://www.naturalearthdata.com/), as published in
nvkelso/natural-earth-vector `geojson/ne_110m_land.geojson`.
"""

from __future__ import annotations

import argparse
import json
import math
import struct
import sys
from pathlib import Path

WIDTH = 720
HEIGHT = 360
CELL_DEG = 0.5
MAGIC = b"MWD1"
HEADER = struct.Struct("<4sHH")

SELFTEST_LAND = (
    ("Berlin", 52.52, 13.405),
    ("Sahara", 23.0, 10.0),
    ("Antarctica", -80.0, 0.0),
)
SELFTEST_SEA = (
    ("mid-Atlantic", 0.0, -30.0),
    ("mid-Pacific", 0.0, -150.0),
)


class BakeError(RuntimeError):
    pass


def _rings(geometry: dict):
    """Yield every polygon as a list of rings (exterior first, holes after)."""
    kind = geometry.get("type")
    coordinates = geometry.get("coordinates")
    if kind == "Polygon":
        yield coordinates
    elif kind == "MultiPolygon":
        yield from coordinates
    else:
        raise BakeError(f"unsupported geometry type {kind!r}")


def _polygon_bbox(polygon):
    xs = [point[0] for ring in polygon for point in ring]
    ys = [point[1] for ring in polygon for point in ring]
    return min(xs), min(ys), max(xs), max(ys)


def _clamp_ring(ring, index, warnings):
    """Clamp longitudes to the map edges and report dateline-spanning rings.

    Natural Earth splits almost every polygon at +/-180. Antarctica is the
    exception: its ring runs along both edges and closes across the south
    pole. The map is already bounded to [-180, 180], so clamping is a no-op
    for that data; the warning records the intentional edge-touching ring.
    """
    clamped = []
    jumped = False
    for lon, lat in ring:
        if lon < -180.0 or lon > 180.0:
            lon = max(-180.0, min(180.0, lon))
        clamped.append((lon, lat))
    for i in range(len(ring) - 1):
        if abs(ring[i + 1][0] - ring[i][0]) > 180.0:
            jumped = True
            break
    if jumped:
        warnings.append(
            f"polygon {index}: ring touches/crosses the +/-180 edge; "
            "clamped it to the map edges"
        )
    return clamped


def load_polygons(path: Path):
    with path.open("r", encoding="utf-8") as handle:
        document = json.load(handle)
    if document.get("type") != "FeatureCollection":
        raise BakeError("input is not a GeoJSON FeatureCollection")
    features = document.get("features")
    if not isinstance(features, list):
        raise BakeError("FeatureCollection has no features array")

    polygons = []
    warnings = []
    for feature in features:
        geometry = feature.get("geometry")
        if not geometry:
            continue
        for polygon in _rings(geometry):
            rings = [
                _clamp_ring(ring, len(polygons), warnings)
                for ring in polygon
                if len(ring) >= 4
            ]
            if not rings:
                continue
            polygons.append((rings, _polygon_bbox(rings)))
    if not polygons:
        raise BakeError("no polygons found")
    for warning in warnings:
        print(f"warning: {warning}", file=sys.stderr)
    return polygons


def _crossings(polygon, latitude):
    """Longitudes where the latitude line crosses the polygon's rings."""
    crossings = []
    for ring in polygon:
        previous = ring[0]
        for point in ring[1:]:
            x0, y0 = previous
            x1, y1 = point
            previous = point
            # A segment that leaps across the map edge is the Antarctica
            # closure (or malformed data). Treat it as the map edge, never
            # as a 360-degree span through the middle of the world.
            if abs(x1 - x0) > 180.0:
                continue
            if (y0 > latitude) != (y1 > latitude):
                crossings.append(x0 + (latitude - y0) * (x1 - x0) / (y1 - y0))
    return crossings


def bake(polygons):
    bits = bytearray(WIDTH * HEIGHT // 8)

    for row in range(HEIGHT):
        latitude = 90.0 - (row + 0.5) * CELL_DEG
        row_crossings = []
        for polygon, (min_x, min_y, max_x, max_y) in polygons:
            if latitude < min_y or latitude > max_y:
                continue
            if min_x > 180.0 or max_x < -180.0:
                continue
            row_crossings.extend(_crossings(polygon, latitude))
        if not row_crossings:
            continue
        if len(row_crossings) % 2:
            raise BakeError(
                f"odd scanline crossings at row {row} ({latitude}): "
                f"{len(row_crossings)}"
            )
        row_crossings.sort()

        for i in range(0, len(row_crossings), 2):
            west = max(-180.0, row_crossings[i])
            east = min(180.0, row_crossings[i + 1])
            if east <= west:
                continue
            # Cell x covers centre lon = -180 + (x + 0.5) * 0.5.
            first = max(0, math.floor((west + 180.0) / CELL_DEG - 0.5) + 1)
            last = min(WIDTH - 1, math.ceil((east + 180.0) / CELL_DEG - 0.5) - 1)
            for column in range(first, last + 1):
                index = row * WIDTH + column
                bits[index // 8] |= 1 << (index % 8)

    dot_count = sum(bin(byte).count("1") for byte in bits)
    return bytes(bits), dot_count


def write_asset(path: Path, bits: bytes):
    path.parent.mkdir(parents=True, exist_ok=True)
    payload = HEADER.pack(MAGIC, WIDTH, HEIGHT) + bits
    path.write_bytes(payload)
    return len(payload)


def cell_for(lat, lon):
    x = int((lon + 180.0) / CELL_DEG)
    y = int((90.0 - lat) / CELL_DEG)
    return min(WIDTH - 1, max(0, x)), min(HEIGHT - 1, max(0, y))


def is_land(bits, lat, lon):
    x, y = cell_for(lat, lon)
    index = y * WIDTH + x
    return bool(bits[index // 8] & (1 << (index % 8)))


def selftest(path: Path, dot_count: int):
    raw = path.read_bytes()
    if raw[:4] != MAGIC:
        raise BakeError("selftest: bad magic")
    width, height = struct.unpack("<HH", raw[4:8])
    if (width, height) != (WIDTH, HEIGHT):
        raise BakeError(f"selftest: dimensions {width}x{height}")
    bits = raw[8:]
    if len(bits) != WIDTH * HEIGHT // 8:
        raise BakeError(f"selftest: unexpected payload size {len(bits)}")
    expected_size = HEADER.size + WIDTH * HEIGHT // 8
    if len(raw) != expected_size:
        raise BakeError(
            f"selftest: file is {len(raw)} bytes, expected {expected_size}"
        )

    problems = []
    for name, lat, lon in SELFTEST_LAND:
        if not is_land(bits, lat, lon):
            problems.append(f"{name} ({lat}, {lon}) should be land")
    for name, lat, lon in SELFTEST_SEA:
        if is_land(bits, lat, lon):
            problems.append(f"{name} ({lat}, {lon}) should be sea")
    if problems:
        raise BakeError("selftest failed: " + "; ".join(problems))
    if dot_count <= 40_000:
        raise BakeError(f"selftest: only {dot_count} land dots, expected > 40,000")

    print(f"selftest: Berlin/Sahara/Antarctica land, mid-Atlantic/mid-Pacific sea")
    print(f"dots: {dot_count}")
    print(f"size: {path.stat().st_size} bytes ({WIDTH}x{HEIGHT} half-degree cells)")


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--input", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    parser.add_argument(
        "--selftest",
        action="store_true",
        help="verify the five reference points and the dot-count floor",
    )
    args = parser.parse_args(argv)

    polygons = load_polygons(args.input)
    bits, dot_count = bake(polygons)
    size = write_asset(args.output, bits)
    print(f"baked {len(polygons)} polygons, {dot_count} land dots, {size} bytes")
    if args.selftest:
        selftest(args.output, dot_count)
    return 0


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except BakeError as error:
        print(f"error: {error}", file=sys.stderr)
        raise SystemExit(1)
