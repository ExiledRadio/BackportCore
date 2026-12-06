package com.exiledradio.backportcore.compat.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.presentation.Presentation;
import com.exiledradio.backportcore.presentation.VideoSections;
import com.exiledradio.backportcore.presentation.client.RenderOptions;
import com.exiledradio.backportcore.presentation.option.CycleOption;
import com.exiledradio.backportcore.presentation.option.OptionScreen;
import com.exiledradio.backportcore.presentation.option.PresentationOption;
import com.exiledradio.backportcore.presentation.option.SliderOption;
import com.exiledradio.backportcore.presentation.option.ToggleOption;
import net.minecraft.client.resources.I18n;
import org.embeddedt.embeddium.impl.gui.framework.TextComponent;
import org.taumc.celeritas.api.OptionGUIConstructionEvent;
import org.taumc.celeritas.api.options.OptionIdentifier;
import org.taumc.celeritas.api.options.control.CyclingControl;
import org.taumc.celeritas.api.options.control.SliderControl;
import org.taumc.celeritas.api.options.control.TickBoxControl;
import org.taumc.celeritas.api.options.structure.OptionGroup;
import org.taumc.celeritas.api.options.structure.OptionImpl;
import org.taumc.celeritas.api.options.structure.OptionPage;
import org.taumc.celeritas.api.options.structure.OptionStorage;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Celeritas replaces Video Settings with its own screen, so Core's video options get a "Backport Core" page of their own
 * in its sidebar. The only class that links to Celeritas: {@link #register()} runs behind a check that it is loaded.
 * The page is built each time Celeritas builds its screen, from what Core's Video Settings would show then, in its
 * sections. Values are Core's own: Celeritas's Apply sets them (saved in {@code options.txt} at once), then
 * {@link Storage#save()} applies a Texture Filtering change once, as closing Core's Video Settings does.
 */
public final class CeleritasVideoPage {

    /** Celeritas's video screen class, by name (a constant, so callers never load this class). */
    public static final String SCREEN = "org.taumc.celeritas.impl.gui.CeleritasVideoOptionsScreen";

    /**
     * Left off the page: Celeritas has its own (Biome Blend, Leaves, Vignette, Chunk Fade-In Duration), and the Preset
     * sets vanilla's settings under Celeritas's other pages.
     */
    static final List<String> CELERITAS_HAS = Arrays.asList("biome_blend_radius", "cutout_leaves", "vignette", "chunk_fade",
            "graphics_preset");

    private static final Storage STORAGE = new Storage();

    private CeleritasVideoPage() {
    }

    /** From Core's client init, when Celeritas is loaded. */
    public static void register() {
        OptionGUIConstructionEvent.BUS.addListener(event -> {
            try {
                OptionPage page = page();
                if (page != null) {
                    event.addPage(page);
                }
            } catch (RuntimeException | LinkageError e) {
                BackportCore.LOGGER.warn("Celeritas: Backport Core's video page could not be built: {}", e.toString());
            }
        });
    }

    /** @return the page, or null when Core has no video option to show */
    static OptionPage page() {
        List<PresentationOption> options = new ArrayList<PresentationOption>();
        List<String> keys = new ArrayList<String>();
        for (PresentationOption o : Presentation.optionsOn(OptionScreen.VIDEO)) {
            if (!CELERITAS_HAS.contains(o.path()) && (o instanceof ToggleOption || o instanceof SliderOption || o instanceof CycleOption)) {
                options.add(o);
                keys.add(o.id());
            }
        }
        List<OptionGroup> groups = new ArrayList<OptionGroup>();
        for (VideoSections.Section section : VideoSections.arrange(keys)) {
            if (section.entries.isEmpty()) {
                continue;
            }
            OptionGroup.Builder group = OptionGroup.createBuilder()
                    .setId(OptionIdentifier.create(BackportCore.MOD_ID, "video/" + section.header.replace('.', '_')));
            for (int i : section.entries) {
                group.add(option(options.get(i)));
            }
            groups.add(group.build());
        }
        if (groups.isEmpty()) {
            return null;
        }
        return new OptionPage(OptionIdentifier.create(BackportCore.MOD_ID, "video"),
                TextComponent.translatable("backportcore.options.celeritas.page"), groups);
    }

    private static OptionImpl<?, ?> option(PresentationOption o) {
        if (o instanceof ToggleOption) {
            ToggleOption t = (ToggleOption) o;
            return named(OptionImpl.createBuilder(Boolean.class, STORAGE), o, Boolean.class)
                    .setBinding((s, v) -> t.set(v), s -> t.get())
                    .setControl(TickBoxControl::new)
                    .build();
        }
        if (o instanceof SliderOption) {
            SliderOption s = (SliderOption) o;
            int steps = steps(s);
            return named(OptionImpl.createBuilder(Integer.class, STORAGE), o, Integer.class)
                    .setBinding((st, i) -> s.set(value(s, steps, i)), st -> (int) Math.round(s.fraction() * steps))
                    .setControl(opt -> new SliderControl(opt, 0, steps, 1, i -> TextComponent.literal(label(s, value(s, steps, i)))))
                    .build();
        }
        CycleOption c = (CycleOption) o;
        String[] names = c.names();
        TextComponent[] texts = new TextComponent[names.length];
        for (int i = 0; i < names.length; i++) {
            texts[i] = TextComponent.translatable(c.valueKeys()[i]);
        }
        return named(OptionImpl.createBuilder(String.class, STORAGE), o, String.class)
                .setBinding((s, v) -> c.set(v), s -> c.get())
                .setControl(opt -> new CyclingControl<String>(opt, names, texts))
                .build();
    }

    /** The id, name, tooltip and greyed state every kind shares. */
    private static <T> OptionImpl.Builder<Object, T> named(OptionImpl.Builder<Object, T> b, PresentationOption o, Class<T> type) {
        String tooltip = o.tooltipKey();
        return b.setId(OptionIdentifier.create(BackportCore.MOD_ID, o.path(), type))
                .setName(TextComponent.translatable(o.labelKey()))
                .setTooltip(tooltip != null ? TextComponent.translatable(tooltip) : TextComponent.literal(""))
                .setEnabledPredicate(o::isActive);
    }

    /** Celeritas's sliders step through whole numbers: one per step of Core's, else a hundred. */
    private static int steps(SliderOption s) {
        double step = s.step();
        return step > 0 ? Math.max(1, (int) Math.round((s.max() - s.min()) / step)) : 100;
    }

    private static double value(SliderOption s, int steps, int i) {
        return s.min() + (s.max() - s.min()) * i / steps;
    }

    /** The value as Core's own slider shows it after the label (OFF at zero, the value's lang string). */
    private static String label(SliderOption s, double v) {
        String text = s.valueText(s.snap(v));
        if (s.wholeKey() != null) {
            return v == 0.0 && s.wholeZeroKey() != null ? I18n.format(s.wholeZeroKey()) : text;
        }
        if (v == 0.0 && s.zeroKey() != null) {
            return I18n.format(s.zeroKey());
        }
        return s.valueKey() != null ? I18n.format(s.valueKey(), text) : text;
    }

    /** Core's options save themselves when set; Apply only finishes what closing Core's Video Settings would. */
    static final class Storage implements OptionStorage<Object> {
        private final Object data = new Object();

        @Override
        public Object getData() {
            return this.data;
        }

        @Override
        public void save() {
            RenderOptions.applyPendingFiltering();
        }
    }
}
