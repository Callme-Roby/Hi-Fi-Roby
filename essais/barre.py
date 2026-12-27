"""Longueur de la ligne de progression du mini-lecteur, lue sur l'écran émulé (en pixels)."""
import struct
import subprocess
import sys
import time


def ligne():
    b = subprocess.run(["adb", "exec-out", "screencap"], capture_output=True).stdout
    w, h = struct.unpack("<II", b[:8])
    d = b[len(b) - w * h * 4:]
    best = 0
    for y in range(h * 2 // 3, h):
        # La ligne part du bord gauche de la barre ; les boutons orange commencent plus loin.
        row, n = d[y * w * 4:(y + 1) * w * 4], 0
        for x in range(w):
            if n == 0 and x > 45:
                break
            r, g, bl = row[x * 4], row[x * 4 + 1], row[x * 4 + 2]
            n = n + 1 if abs(r - 240) < 6 and abs(g - 164) < 6 and abs(bl - 60) < 6 else 0
            best = max(best, n)
    return best


attendu, mesures = sys.argv[1], []
for _ in range(4):
    mesures.append(ligne())
    time.sleep(.6)
print(f"Ligne de progression, {attendu} : {mesures}")
if attendu == "lecture":
    bon = all(b > a for a, b in zip(mesures, mesures[1:]))
else:
    bon = len(set(mesures)) == 1 and mesures[0] > 0
sys.exit(0 if bon else 1)
