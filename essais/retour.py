"""Suit l'écran pendant dix secondes après une tentative de sortie : « = » c'est Socle, « x » c'est autre chose."""
import struct
import subprocess
import sys
import time


def ecran():
    b = subprocess.run(["adb", "exec-out", "screencap"], capture_output=True).stdout
    w, h = struct.unpack("<II", b[:8])
    d = b[len(b) - w * h * 4:]
    # Sans le haut (message, heure) ni le bas (barre d'Android).
    return [d[(y * w + x) * 4:(y * w + x) * 4 + 3] for y in range(h * 3 // 10, h * 85 // 100, 12) for x in range(0, w, 12)]


def pareil(a, b):
    ecart = sum(any(abs(p - q) > 24 for p, q in zip(m, n)) for m, n in zip(a, b))
    return ecart < len(a) * .02


def suivre(commande):
    avant = ecran()
    action = subprocess.Popen(["adb", "shell", commande], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    debut, trace = time.time(), ""
    while time.time() - debut < 10:
        trace += "=" if pareil(avant, ecran()) else "x"
        time.sleep(.1)
    action.wait(timeout=20)
    return trace


if __name__ == "__main__":
    t = suivre(sys.argv[2])
    bon = t.endswith("====")
    print(f"Garde, {sys.argv[1]} : {'Socle est revenu' if bon else 'ÉCHEC'} {t}")
    sys.exit(0 if bon else 1)
