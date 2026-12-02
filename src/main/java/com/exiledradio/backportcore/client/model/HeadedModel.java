package com.exiledradio.backportcore.client.model;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** 26.3's {@code HeadedModel}: where a worn block or skull sits. */
@SideOnly(Side.CLIENT)
public interface HeadedModel {

    ModelPart getHead();
}
