"""Sample the supplied cubic SVG contours at build time, once per APK."""
import json
import math
import re
from pathlib import Path

POINTS = 48
ORDER = ("Flower", "Puffy Diamond", "Soft Burst", "4-Leaf Clover", "Sunny", "Gem", "6-Sided Cookie")


def sample(path):
    # Flatten the Figma cubics in the 96x96 viewBox. Polar samples share an
    # orientation across all shapes, avoiding self intersections during a morph.
    if not re.fullmatch(r"M[-0-9. ]+(?:C[-0-9. ]+)+Z", path):
        raise ValueError("Expected a single closed cubic contour")
    start, *curves = path[1:-1].split("C")
    a = complex(*map(float, start.split())) - (48 + 48j)
    flat = [a]
    for curve in curves:
        x1, y1, x2, y2, x3, y3 = map(float, curve.split())
        b, c, d = (complex(x, y) - (48 + 48j) for x,y in ((x1,y1),(x2,y2),(x3,y3)))
        for step in range(1, 17):
            t = step / 16
            u = 1 - t
            flat.append(u**3*a + 3*u*u*t*b + 3*u*t*t*c + t**3*d)
        a = d
    flat.append(flat[0])
    result = []
    for i in range(POINTS):
        angle = math.tau * i / POINTS - math.pi / 2
        inverse = complex(math.cos(angle), -math.sin(angle))
        rotated = [p*inverse for p in flat]
        hits = [p.real - p.imag*(q.real-p.real)/(q.imag-p.imag)
                for p,q in zip(rotated,rotated[1:]) if (p.imag > 0) != (q.imag > 0)]
        radius = max(hits)/48
        if not .35 <= radius <= 1.42:
            raise ValueError(f"Invalid Figma contour at point {i}")
        result.append(radius)
    return result


def generate(destination):
    data = json.loads(Path("mod/assets/m3-shapes.json").read_text())
    arrays = []
    for name in ORDER:
        values = sample(data[name])
        arrays.append("        {" + ",".join(f"{v:.5f}f" for v in values) + "}, // "+name)
    (destination/"TelegyouContours.java").write_text(
        "package org.telegram.messenger;\n\nfinal class TelegyouContours {\n"
        f"    static final int POINTS = {POINTS};\n"
        "    static final float[][] RADII = {\n" + "\n".join(arrays) +
        "\n    };\n    private TelegyouContours() {}\n}\n", encoding="ascii")
    print(f"Telegyou: sampled {len(arrays)} Figma shapes at {POINTS} angles")
