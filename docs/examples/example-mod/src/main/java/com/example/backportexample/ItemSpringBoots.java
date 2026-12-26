package com.example.backportexample;

import com.exiledradio.backportcore.attribute.CoreAttributes;
import com.google.common.collect.Multimap;

import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;

import java.util.UUID;

/** Boots that use two of today's attributes, which Core adds to 1.12.2: walk up full blocks, and jump higher. */
public class ItemSpringBoots extends ItemArmor {

    /** Any fixed random ids: java.util.UUID.randomUUID() once, then keep them. */
    private static final UUID STEP = UUID.fromString("5f0ad1d6-0c49-4c53-9a4e-0f4c6f2f7d11");
    private static final UUID JUMP = UUID.fromString("b1b7f2f0-76b2-4c1d-8f0e-6a6c1d9d5a22");

    public ItemSpringBoots() {
        super(ArmorMaterial.IRON, 0, EntityEquipmentSlot.FEET);
    }

    @Override
    public Multimap<String, AttributeModifier> getAttributeModifiers(EntityEquipmentSlot slot, ItemStack stack) {
        Multimap<String, AttributeModifier> map = super.getAttributeModifiers(slot, stack);
        if (slot == EntityEquipmentSlot.FEET) {
            map.put(CoreAttributes.STEP_HEIGHT.getName(), new AttributeModifier(STEP, "backportexample:step", 0.5D, 0));
            map.put(CoreAttributes.JUMP_STRENGTH.getName(), new AttributeModifier(JUMP, "backportexample:jump", 0.2D, 0));
        }
        return map;
    }
}
