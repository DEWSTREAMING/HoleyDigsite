package com.holeydigsite.client;

import com.holeydigsite.HoleyDigsite;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/** Client entry point: the Config button on the Mods screen, and the Potato texture pack. */
@Mod(value = HoleyDigsite.MODID, dist = Dist.CLIENT)
public final class HoleyDigsiteClient {
    public HoleyDigsiteClient(IEventBus modBus, ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        modBus.addListener(PotatoTextures::addPackFinder);
        modBus.addListener(CinematicTextures::addPackFinder);
        modBus.addListener(PotatoTextures::onConfigReload);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(PotatoTextures::onScreenClosing);
    }
}
