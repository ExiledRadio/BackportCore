package com.exiledradio.backportcore.client.model;

import java.util.ArrayList;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** 26.3's {@code MeshDefinition}: the unposed root part. */
@SideOnly(Side.CLIENT)
public final class MeshDefinition {

    private final PartDefinition root = new PartDefinition(new ArrayList<CubeListBuilder.Def>(), PartPose.ZERO);

    public PartDefinition getRoot() {
        return root;
    }
}
