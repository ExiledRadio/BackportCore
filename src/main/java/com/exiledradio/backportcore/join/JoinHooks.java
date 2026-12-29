package com.exiledradio.backportcore.join;

import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.text.ITextComponent;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Patches P200 and P201 ({@code asm.JoinWithoutCoreTransformer}): {@code PacketBuffer} writes a stack or a text as the client the
 * packet is for can read it. Set per packet, on the thread that writes it; with every player on the server's own Core
 * each call is one field read.
 *
 * @since 1.9.0
 */
public final class JoinHooks {

    /** How many connections are translated now. */
    static final AtomicInteger connections = new AtomicInteger();
    private static final ThreadLocal<ClientView> VIEW = new ThreadLocal<ClientView>();

    private JoinHooks() {
    }

    static void begin(ClientView view) {
        VIEW.set(view);
    }

    static void end() {
        VIEW.remove();
    }

    /** {@link PacketBuffer#writeItemStack}, first. */
    public static ItemStack stack(ItemStack stack) {
        if (connections.get() == 0 || stack == null) {
            return stack;
        }
        ClientView view = VIEW.get();
        return view == null ? stack : JoinItems.out(view, stack);
    }

    /** {@link PacketBuffer#writeTextComponent}, first. */
    public static ITextComponent text(ITextComponent text) {
        if (connections.get() == 0 || text == null) {
            return text;
        }
        ClientView view = VIEW.get();
        return view == null ? text : JoinText.out(view, text);
    }

    /** Runs {@code body} with stacks and texts written for {@code view}. */
    static void with(ClientView view, Body body) throws Exception {
        ClientView before = VIEW.get();
        connections.incrementAndGet();
        VIEW.set(view);
        try {
            body.run();
        } finally {
            connections.decrementAndGet();
            VIEW.set(before);
        }
    }

    interface Body {
        void run() throws Exception;
    }
}
