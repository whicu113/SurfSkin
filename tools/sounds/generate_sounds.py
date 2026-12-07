"""Synthesizes original 16-bit mono WAV sound effects for SurfSkin Case Opening.

No external audio files or copyrighted samples are used.
Output directory: app/src/main/res/raw/
"""

import math
import os
import random
import struct
import wave

SAMPLE_RATE = 22050
PEAK_LINEAR = 0.707  # approx -3 dBFS
ROOT_DIR = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
OUT_DIR = os.path.join(ROOT_DIR, "app", "src", "main", "res", "raw")


def apply_fade(samples, fade_in_ms=4.0, fade_out_ms=12.0):
    n = len(samples)
    fi = min(n // 2, int(SAMPLE_RATE * fade_in_ms / 1000.0))
    fo = min(n // 2, int(SAMPLE_RATE * fade_out_ms / 1000.0))
    for i in range(fi):
        samples[i] *= i / max(1, fi)
    for i in range(fo):
        samples[n - 1 - i] *= i / max(1, fo)
    return samples


def normalize_and_write(filename, samples, target_peak=PEAK_LINEAR):
    os.makedirs(OUT_DIR, exist_ok=True)
    peak = max((abs(s) for s in samples), default=0.0)
    scale = (target_peak / peak) if peak > 1e-9 else 1.0
    path = os.path.join(OUT_DIR, filename)
    with wave.open(path, "wb") as wf:
        wf.setnchannels(1)
        wf.setsampwidth(2)
        wf.setframerate(SAMPLE_RATE)
        frames = bytearray()
        for s in samples:
            v = max(-1.0, min(1.0, s * scale))
            frames.extend(struct.pack("<h", int(v * 32767.0)))
        wf.writeframes(bytes(frames))
    return os.path.getsize(path)


def synth_tone(duration_ms, fn):
    count = int(SAMPLE_RATE * duration_ms / 1000.0)
    return [fn(i / SAMPLE_RATE, duration_ms / 1000.0) for i in range(count)]


def lowpass_simple(samples, alpha=0.25):
    out = []
    prev = 0.0
    for s in samples:
        prev = prev + alpha * (s - prev)
        out.append(prev)
    return out


def gen_button_click():
    s = synth_tone(45, lambda t, d: (
        math.sin(2 * math.pi * (820 - 340 * (t / d)) * t) * math.exp(-t * 65.0)
        + 0.25 * math.sin(2 * math.pi * 1450 * t) * math.exp(-t * 110.0)
    ))
    return apply_fade(s, 2.0, 8.0)


def gen_item_hover():
    s = synth_tone(28, lambda t, d: (
        math.sin(2 * math.pi * (620 - 160 * (t / d)) * t) * math.exp(-t * 95.0)
    ))
    return apply_fade(s, 2.0, 8.0)


def gen_tick():
    s = synth_tone(34, lambda t, d: (
        math.sin(2 * math.pi * (1150 - 450 * (t / d)) * t) * math.exp(-t * 90.0)
        + 0.3 * math.sin(2 * math.pi * 480 * t) * math.exp(-t * 75.0)
    ))
    return apply_fade(s, 1.5, 6.0)


def gen_stop_thud():
    s = synth_tone(150, lambda t, d: (
        math.sin(2 * math.pi * (175 - 95 * (t / d)) * t) * math.exp(-t * 22.0)
        + 0.35 * math.sin(2 * math.pi * 92 * t) * math.exp(-t * 18.0)
    ))
    return apply_fade(s, 2.0, 20.0)


def gen_chest_open():
    s = synth_tone(320, lambda t, d: (
        0.65 * math.sin(2 * math.pi * (160 + 220 * (t / d)) * t) * math.sin(math.pi * t / d)
        + 0.35 * math.sin(2 * math.pi * (320 + 260 * (t / d)) * t) * math.exp(-t * 4.5)
    ))
    return apply_fade(s, 8.0, 35.0)


def gen_chest_mechanical():
    rng = random.Random(7)
    raw = synth_tone(210, lambda t, d: (
        0.5 * math.sin(2 * math.pi * 420 * t) * math.exp(-t * 32.0)
        + 0.4 * math.sin(2 * math.pi * 760 * max(0.0, t - 0.06)) * (1.0 if t > 0.06 else 0.0) * math.exp(-max(0.0, t - 0.06) * 28.0)
        + 0.15 * (rng.random() * 2.0 - 1.0) * math.exp(-t * 24.0)
    ))
    return apply_fade(lowpass_simple(raw, 0.35), 3.0, 20.0)


def gen_roulette_start():
    rng = random.Random(19)
    raw = synth_tone(260, lambda t, d: (
        0.55 * math.sin(2 * math.pi * (240 + 420 * (t / d)) * t) * math.sin(math.pi * t / d)
        + 0.25 * (rng.random() * 2.0 - 1.0) * math.sin(math.pi * t / d)
    ))
    return apply_fade(lowpass_simple(raw, 0.28), 8.0, 30.0)


def gen_chord_reveal(duration_ms, freqs, decay=3.2):
    def sample(t, d):
        val = 0.0
        step = d / (len(freqs) * 2.4)
        for idx, f in enumerate(freqs):
            dt = t - idx * min(step, 0.09)
            if dt > 0.0:
                env = math.exp(-dt * decay) * min(1.0, dt / 0.012)
                val += (0.7 * math.sin(2 * math.pi * f * dt) + 0.25 * math.sin(2 * math.pi * (f * 2.0) * dt)) * env
        return val
    return apply_fade(synth_tone(duration_ms, sample), 5.0, 60.0)


def main():
    specs = [
        ("button_click.wav", gen_button_click(), 0.55),
        ("item_hover.wav", gen_item_hover(), 0.32),
        ("tick.wav", gen_tick(), 0.55),
        ("stop_thud.wav", gen_stop_thud(), 0.70),
        ("chest_open.wav", gen_chest_open(), 0.68),
        ("chest_mechanical.wav", gen_chest_mechanical(), 0.65),
        ("roulette_start.wav", gen_roulette_start(), 0.65),
        ("reveal_common.wav", gen_chord_reveal(360, [440.0, 554.37], decay=5.5), 0.65),
        ("reveal_rare.wav", gen_chord_reveal(560, [440.0, 554.37, 659.25], decay=4.2), 0.68),
        ("reveal_epic.wav", gen_chord_reveal(760, [392.0, 493.88, 587.33, 783.99], decay=3.4), 0.70),
        ("reveal_covert.wav", gen_chord_reveal(950, [293.66, 440.0, 554.37, 659.25, 880.0], decay=2.8), 0.70),
        ("reveal_legendary.wav", gen_chord_reveal(1250, [261.63, 392.0, 523.25, 659.25, 783.99, 1046.5], decay=2.2), 0.707),
    ]
    total_bytes = 0
    for name, samples, peak in specs:
        size = normalize_and_write(name, samples, target_peak=peak)
        total_bytes += size
        print(f"{name}: {size} bytes")
    print(f"Total: {total_bytes} bytes ({total_bytes / 1024:.1f} KB)")


if __name__ == "__main__":
    main()
