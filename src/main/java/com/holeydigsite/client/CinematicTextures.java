package com.holeydigsite.client;

import com.holeydigsite.HoleyDigsite;
import com.holeydigsite.util.GraphicsConfig;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.BuiltInPackSource;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.AddPackFindersEvent;

import java.util.Optional;

/**
 * The mod's "Cinematic textures" pack ({@code resourcepacks/cinematic}, made by {@code tools/make_cinematic_pack.py}):
 * animations that step blend between frames instead. Offered, and then always on, only while the setting is Cinematic.
 * {@link PotatoTextures#sync()} adds and drops both packs with one reload.
 */
public final class CinematicTextures {
    private CinematicTextures() {}

    public static final String ID = "mod/" + HoleyDigsite.MODID + ":cinematic";

    public static void addPackFinder(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.CLIENT_RESOURCES) {
            return;
        }
        var file = ModList.get().getModFileById(HoleyDigsite.MODID).getFile();
        var path = file.findResource("resourcepacks/cinematic");
        var info = new PackLocationInfo(ID, Component.translatable("holeydigsite.pack.cinematic"), PackSource.BUILT_IN, Optional.empty());
        event.addRepositorySource(consumer -> {
            if (!GraphicsConfig.cinematic()) {
                return;
            }
            Pack pack = Pack.readMetaAndCreate(info, BuiltInPackSource.fromName(p -> new PathPackResources(p, path)),
                    PackType.CLIENT_RESOURCES, new PackSelectionConfig(true, Pack.Position.TOP, false));
            if (pack != null) {
                consumer.accept(pack);
            }
        });
    }
}
