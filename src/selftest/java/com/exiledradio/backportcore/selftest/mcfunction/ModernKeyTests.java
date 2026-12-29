package com.exiledradio.backportcore.selftest.mcfunction;

import com.exiledradio.backportcore.mcfunction.text.ModernKeys;
import com.exiledradio.backportcore.mcfunction.text.Texts;
import com.exiledradio.backportcore.structure.ModernIds;

import net.minecraft.util.text.translation.I18n;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/** Today's translation keys in data pack text ({@link ModernKeys}). Group {@code modernkeys}, also in {@code playtestfixes}. */
@SuppressWarnings("deprecation")
public final class ModernKeyTests {

    private ModernKeyTests() {
    }

    public static void schedule() {
        then(1, "modern keys", world -> {
            String said = Texts.parse("{\"color\":\"green\",\"text\":\" +1 \",\"extra\":[{\"translate\":\"enchantment.minecraft.looting\"},{\"text\":\" \"},"
                    + "{\"translate\":\"enchantment.level.2\"},{\"text\":\" \"},{\"translate\":\"item.minecraft.enchanted_book\"}]}").getUnformattedText();
            check("modern keys: BlazeandCave's reward line", " +1 Looting II Enchanted Book".equals(said), said);
            String[][] names = {{"item.minecraft.golden_apple", "Golden Apple"}, {"block.minecraft.magenta_wool", "Magenta Wool"},
                    {"block.minecraft.water", null}, {"entity.minecraft.cow", "Cow"}, {"entity.minecraft.iron_golem", "Iron Golem"},
                    {"entity.minecraft.villager.leatherworker", "Leatherworker"}, {"enchantment.minecraft.sweeping_edge", "Sweeping Edge"},
                    {"enchantment.minecraft.binding_curse", "Curse of Binding"}, {"effect.minecraft.jump_boost", "Jump Boost"},
                    {"color.minecraft.light_blue", "Light Blue"}, {"color.minecraft.light_gray", "Light Gray"},
                    {"item.minecraft.splash_potion.effect.healing", "Splash Potion of Healing"},
                    {"biome.minecraft.old_growth_pine_taiga", "Old Growth Pine Taiga"}};
            for (String[] n : names) {
                String got = I18n.translateToLocal(n[0]);
                check("modern keys: " + n[0], n[1] == null ? !got.equals(n[0]) && !got.endsWith(".name") : n[1].equals(got), got);
            }
            List<String> raw = new ArrayList<String>();
            for (String id : ModernIds.names("item")) {
                String p = id.substring(id.indexOf(':') + 1);
                if (!I18n.canTranslate((ModernIds.hasBlock(id) ? "block" : "item") + ".minecraft." + p)) {
                    raw.add(p);
                }
            }
            check("modern keys: every item and block of today's game has a name", raw.isEmpty(), raw);
            ModernKeys.apply();
            check("modern keys: a second run changes nothing", "Enchanted Book".equals(I18n.translateToLocal("item.minecraft.enchanted_book")), "");
            report();
        });
    }

    /** Dev only: {@code eclipse/modern_keys.txt}, a key per line, gets its names written beside it. */
    private static void report() {
        File in = new File("modern_keys.txt");
        if (!in.isFile()) {
            return;
        }
        try {
            StringBuilder sb = new StringBuilder();
            for (String k : Files.readAllLines(in.toPath(), StandardCharsets.UTF_8)) {
                sb.append(I18n.canTranslate(k) ? "ok  " : "RAW ").append(k).append(" = ").append(I18n.translateToLocal(k)).append('\n');
            }
            Files.write(new File("modern_keys_out.txt").toPath(), sb.toString().getBytes(StandardCharsets.UTF_8));
        } catch (java.io.IOException e) {
            check("modern keys: report", false, e);
        }
    }
}
