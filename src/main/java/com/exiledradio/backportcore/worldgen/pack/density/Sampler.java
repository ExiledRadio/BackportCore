package com.exiledradio.backportcore.worldgen.pack.density;

/**
 * A density function ready to be asked for values. A volume's values and a single point's can differ in the last bit,
 * as today's do, so each caller has to ask the way the game asks.
 */
public abstract class Sampler {

    /** Fills the first {@code v.size} values of {@code out}. */
    public abstract void fill(Ctx c, float[] out, Volume v);

    public abstract float at(Ctx c, int x, int y, int z);

    /** Every value on its own. */
    static void eachPoint(Sampler s, Ctx c, float[] out, Volume v) {
        int i = 0;
        for (int ix = 0; ix < v.sizeX; ix++) {
            int x = v.x(ix);
            for (int iz = 0; iz < v.sizeZ; iz++) {
                int z = v.z(iz);
                for (int iy = 0; iy < v.sizeY; iy++) {
                    out[i++] = s.at(c, x, v.y(iy), z);
                }
            }
        }
    }
}
