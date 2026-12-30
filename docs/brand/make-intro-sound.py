#!/usr/bin/env python3
"""The sound under the BUIS intro, made from scratch (no samples, so no licence). Needs numpy.

A tick and a rising hum as the tube switches on, a deep two-note hit when the logo opens (HIT, the moment of
IntroTimeline.LINE), a shimmer with the light over the chrome (SHINE), then it dies out with the way through.
LEAD comes before it: near silence that IntroSound loops until the first light, so the tv's speakers are awake by then.
"""
import pathlib, wave
import numpy as np

SR, LENGTH, HIT, SHINE = 48_000, 2.4, 0.26, 0.90
LEAD = 0.5  # IntroSound.LEAD_FRAMES
t = np.arange(int(SR * LENGTH)) / SR
rng = np.random.default_rng(7)


def since(start):
    """Time since start and whether it has begun."""
    x = t - start
    return np.maximum(x, 0), x >= 0


def note(start, freq, decay, attack=0.004, drop=0.0):
    """A sine that dies out; drop: starts that much higher and falls to freq, as a drum does."""
    x, on = since(start)
    phase = 2 * np.pi * (freq * x + freq * drop * 0.03 * (1 - np.exp(-x / 0.03)))
    return np.sin(phase) * np.exp(-x / decay) * np.minimum(x / attack, 1) * on


def noise(start, decay, low, high):
    spec = np.fft.rfft(rng.standard_normal(t.size))
    f = np.fft.rfftfreq(t.size, 1 / SR)
    spec[(f < low) | (f > high)] = 0
    x, on = since(start)
    n = np.fft.irfft(spec, t.size)
    return n / np.abs(n).max() * np.exp(-x / decay) * np.minimum(x / 0.002, 1) * on


# Switching on.
hum_env = np.clip(t / HIT, 0, 1) ** 2 * np.clip((HIT + 0.03 - t) / 0.03, 0, 1)  # cut off at once, it clicks
on = 0.10 * noise(0, 0.012, 1200, 5000) + 0.10 * hum_env * np.sin(2 * np.pi * (180 * t + 900 * t**2))

# "Doe-DOEM": D3, then A2 below it. Not lower: a tv's small speakers have nothing under 100 Hz, and the overtones carry it.
def hit(start, f, decay, level):
    return level * (note(start, f, decay, attack=0.006, drop=1.0) + 0.6 * note(start, 2 * f, decay * 0.8, attack=0.006)
                    + 0.35 * note(start, 3 * f, decay * 0.6, attack=0.006) + 0.18 * note(start, 4 * f, decay * 0.45, attack=0.006)
                    + 0.06 * noise(start, 0.02, 150, 900))
hits = hit(HIT, 146.83, 0.16, 0.5) + hit(HIT + 0.17, 110.0, 0.5, 0.9)

# An open fifth above it (A, E, A), and the shimmer; a little different left and right for width.
def air(detune):
    pad = sum(l * note(HIT + 0.17, f * detune, 0.6, attack=0.05) for f, l in ((220, 0.16), (329.63, 0.12), (440, 0.07)))
    glint = sum(l * note(SHINE + d, f * detune, 0.28, attack=0.02) for f, l, d in ((1318.5, 0.05, 0), (1760, 0.045, 0.09), (2637, 0.03, 0.18)))
    return pad + glint

stereo = np.stack([on + hits + air(d) for d in (0.9985, 1.0015)], axis=1)
stereo *= np.clip((LENGTH - t) / 0.5, 0, 1)[:, None]
stereo *= 0.6 / np.abs(stereo).max()  # -4.4 dB peak and no limiter: driving it hard is what made it crackle
lead = rng.integers(-1, 2, (int(SR * LEAD), 2)) / 32767  # not pure zeros, some amplifiers sleep on those

out = pathlib.Path(__file__).resolve().parents[2] / "app/src/main/res/raw/intro.wav"
out.parent.mkdir(exist_ok=True)
with wave.open(str(out), "wb") as w:  # 44 bytes of header, then the samples: IntroSound reads it that way
    w.setnchannels(2); w.setsampwidth(2); w.setframerate(SR)
    w.writeframes((np.concatenate([lead, stereo]) * 32767).round().astype("<i2").tobytes())
print("done:", out)
