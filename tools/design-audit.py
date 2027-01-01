#!/usr/bin/env python3
"""The design check: every gap on the 8-point grid, every piece of text on the type scale.
Run it after changing a screen. It prints what's off and exits 1. Artwork with its own sizes is listed in ART."""
import glob, os, re, sys
ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
GRID = {0, 2, 4, 8, 12, 16, 24, 32, 40, 48, 56, 64, 72, 80, 96, 104, 120, 144, 160}
ART = {"Wrapped.kt": "story posters, medals and the share poster", "Theme.kt": "defines the scale", "LiquidMetal.kt": "the look's own title", "SignIn.kt": "the G mark"}
CALL = re.compile(r"\b(?:padding|spacedBy)\(((?:[^()]|\([^()]*\))*)\)")
bad, text = [], 0
for f in sorted(glob.glob(ROOT + "/app/src/main/java/org/systemoverload/team/ui/**/*.kt", recursive=True)):
    name = os.path.basename(f)
    for i, line in enumerate(open(f), 1):
        code = line.split("//")[0]; text += len(re.findall(r"\bT\.\w+", code))
        if name in ART or "lines up with" in line: continue
        for m in CALL.finditer(code):
            for v in re.findall(r"(?<![\w.])(\d+(?:\.\d+)?)\.dp", m[1]):
                if float(v) not in GRID: bad.append(f"{name}:{i} gap {v}")
        for v in re.findall(r"fontSize = [\d.]+\.sp", code): bad.append(f"{name}:{i} {v}")
print("\n".join(bad)); print(f"{'FAIL' if bad else 'OK'}: {len(bad)} off the grid or scale, {text} pieces of text on the scale"); sys.exit(bool(bad))
