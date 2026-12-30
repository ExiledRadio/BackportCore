package com.exiledradio.backportcore.catalog;

import com.exiledradio.backportcore.util.ResourceIds;

import javax.annotation.Nullable;
import java.util.Set;

/**
 * The {@link Catalog} as one release saw it: what a data pack of that version means by an id. A name the release
 * had and the data fixers renamed later ({@code minecraft:grass} at 1.20) answers with today's entry
 * ({@code minecraft:short_grass}); a name the release did not have answers null.
 *
 * @since 1.8.0
 */
public final class At {

    public final Catalog.Version version;

    At(Catalog.Version version) {
        this.version = version;
    }

    /** @return the block a pack of this release means by {@code id}, under today's name, or null */
    @Nullable
    public Entry block(String id) {
        return find(id, true);
    }

    /** @return the item a pack of this release means by {@code id}, under today's name, or null */
    @Nullable
    public Entry item(String id) {
        return find(id, false);
    }

    @Nullable
    private Entry find(String id, boolean block) {
        String name = ResourceIds.full(id);
        Entry here = block ? Catalog.block(name) : Catalog.item(name);
        if (here == null || !here.in(this.version.version)) {
            return null;
        }
        // Follow the renames made after this release.
        for (Catalog.Rename r : Catalog.renames()) {
            if (r.dataVersion > this.version.dataVersion && r.from.equals(name) && (block ? r.block : r.item)) {
                name = r.to;
            }
        }
        Entry today = block ? Catalog.block(name) : Catalog.item(name);
        return today != null ? today : here;
    }

    /** @return the members of a vanilla tag at this release, nested tags followed, as this release names them */
    public Set<String> tag(String registry, String tag) {
        return Catalog.tagMembers(registry, tag, this.version);
    }

    /** @return the vanilla tag ids of a registry ({@code "block"}, {@code "item"}) at this release */
    public Set<String> tags(String registry) {
        return Catalog.tagIds(registry, this.version);
    }
}
