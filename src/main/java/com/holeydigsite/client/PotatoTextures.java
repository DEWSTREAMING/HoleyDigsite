package com.holeydigsite.client;

import com.holeydigsite.HoleyDigsite;
import com.holeydigsite.util.GraphicsConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.BuiltInPackSource;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.neoforged.fml.ModList;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.event.AddPackFindersEvent;

import java.util.Optional;

/**
 * The mod's "Potato textures" pack ({@code resourcepacks/potato}, made by {@code tools/make_potato_pack.py}): animations
 * that blend between frames step instead, which saves several milliseconds every tick. It is only offered, and then always
 * on, while the graphics setting is Potato; changing the setting reloads resources when the pack has to come or go.
 */
public final class PotatoTextures {
    private PotatoTextures() {}

    public static final String ID = "mod/" + HoleyDigsite.MODID + ":potato";

    public static void addPackFinder(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.CLIENT_RESOURCES) {
            return;
        }
        var file = ModList.get().getModFileById(HoleyDigsite.MODID).getFile();
        var path = file.findResource("resourcepacks/potato");
        var info = new PackLocationInfo(ID, Component.translatable("holeydigsite.pack.potato"), PackSource.BUILT_IN, Optional.empty());
        // Looked at again on every pack reload, so switching the setting adds or drops it
        event.addRepositorySource(consumer -> {
            if (GraphicsConfig.mode() != GraphicsConfig.Mode.POTATO) {
                return;
            }
            Pack pack = Pack.readMetaAndCreate(info, BuiltInPackSource.fromName(p -> new PathPackResources(p, path)),
                    PackType.CLIENT_RESOURCES, new PackSelectionConfig(true, Pack.Position.TOP, false));
            if (pack != null) {
                consumer.accept(pack);
            }
        });
    }

    public static void onConfigReload(ModConfigEvent.Reloading event) {
        if (event.getConfig().getSpec() == GraphicsConfig.SPEC) {
            Minecraft.getInstance().execute(PotatoTextures::sync);
        }
    }

    /** Settings changed in the game save without always firing a reload event, so check when their screen closes. */
    public static void onScreenClosing(net.neoforged.neoforge.client.event.ScreenEvent.Closing event) {
        if (event.getScreen() instanceof net.neoforged.neoforge.client.gui.ConfigurationScreen
                || event.getScreen() instanceof net.neoforged.neoforge.client.gui.ConfigurationScreen.ConfigurationSectionScreen) {
            Minecraft.getInstance().execute(PotatoTextures::sync);
        }
    }

    /** Adds or drops the pack to match the setting, and reloads resources if that changed anything. */
    public static void sync() {
        Minecraft mc = Minecraft.getInstance();
        var repo = mc.getResourcePackRepository();
        boolean want = GraphicsConfig.mode() == GraphicsConfig.Mode.POTATO;
        boolean wantCinematic = GraphicsConfig.cinematic();
        if (want == repo.getSelectedIds().contains(ID) && wantCinematic == repo.getSelectedIds().contains(CinematicTextures.ID)) {
            return;
        }
        repo.reload();
        mc.reloadResourcePacks();
    }
}
