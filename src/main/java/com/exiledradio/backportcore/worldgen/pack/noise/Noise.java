package com.exiledradio.backportcore.worldgen.pack.noise;

import com.exiledradio.backportcore.worldgen.pack.density.Range;
import com.exiledradio.backportcore.worldgen.pack.density.Volume;

/** A noise: the same value for the same place, always. */
public abstract class Noise {
    /** Silence. */
    public static final Noise NONE = new Noise() {
        @Override
        public Range range() {
            return Range.exact(0.0F);
        }

        @Override
        public float get(double x, double y, double z) {
            return 0.0F;
        }

        @Override
        public float get(double x, double z) {
            return 0.0F;
        }
    };


    public abstract Range range();

    public abstract float get(double x, double y, double z);

    /** Two dimensions: the noise's own way of it (a perlin's is the slice at y 0). */
    public abstract float get(double x, double z);

    /** Adds the noise, times {@code amplitude}, to every point of the volume. */
    public void addTo(float[] out, Volume v, double xzScale, double yScale, float amplitude) {
        int i = 0;
        for (int ix = 0; ix < v.sizeX; ix++) {
            double x = (double) v.x(ix) * xzScale;
            for (int iz = 0; iz < v.sizeZ; iz++) {
                double z = (double) v.z(iz) * xzScale;
                for (int iy = 0; iy < v.sizeY; iy++) {
                    out[i] = out[i] + amplitude * this.get(x, (double) v.y(iy) * yScale, z);
                    i++;
                }
            }
        }
    }
}
