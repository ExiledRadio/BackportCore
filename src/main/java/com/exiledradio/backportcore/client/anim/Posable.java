package com.exiledradio.backportcore.client.anim;

/**
 * What an animation channel moves: modern {@code ModelPart}'s offsets. Implemented by the 26.x model part
 * ({@code client.model.ModelPart}), by {@link AnimatedPart} (a 1.12 {@code ModelRenderer}) and by {@link PlainPose}
 * (plain numbers). No client types, so self-tests can sample poses on a dedicated server.
 */
public interface Posable {

    void offsetPos(Vec3f v);

    void offsetRotation(Vec3f v);

    void offsetScale(Vec3f v);
}
