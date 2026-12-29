"""Where 26.3 puts structures of the placement type concentric_rings (strongholds), before it looks for a fitting biome.

    python tools/vanilla-oracle/concentric_rings.py

Prints the start chunks for two seeds. The self-test OverrideTests holds Core's structure/ConcentricRings against the first list.
"""
import math


class JavaRandom:
    """java.util.Random, written out."""

    def __init__(self, seed):
        self.seed = (seed ^ 0x5DEECE66D) & ((1 << 48) - 1)

    def next(self, bits):
        self.seed = (self.seed * 0x5DEECE66D + 0xB) & ((1 << 48) - 1)
        value = self.seed >> (48 - bits)
        return value - (1 << bits) if value >= (1 << (bits - 1)) else value

    def next_double(self):
        return (((self.next(26) & ((1 << 26) - 1)) << 27) + (self.next(27) & ((1 << 27) - 1))) * (1.0 / (1 << 53))

    def next_long(self):
        self.next(32)
        self.next(32)


def java_round(x):
    return math.floor(x + 0.5)


def rings(seed, distance, spread, count):
    random = JavaRandom(seed)
    angle = random.next_double() * math.pi * 2
    in_ring = 0
    ring = 0
    chunks = []
    for i in range(count):
        chunks_out = (4 * distance + distance * ring * 6) + (random.next_double() - 0.5) * (distance * 2.5)
        chunks.append((int(java_round(math.cos(angle) * chunks_out)), int(java_round(math.sin(angle) * chunks_out))))
        random.next_long()  # the game seeds its biome search with this
        angle += math.pi * 2 / spread
        in_ring += 1
        if in_ring == spread:
            in_ring = 0
            ring += 1
            spread = min(spread + 2 * spread // (ring + 1), count - i)
            angle += random.next_double() * math.pi * 2
    return chunks


if __name__ == '__main__':
    print(rings(12345, 32, 3, 12))
    print(rings(-4172144997902289642, 32, 3, 4))
