package com.holeydigsite.client;

import com.holeydigsite.economy.Selling;
import com.holeydigsite.item.BlueprintItem;
import com.holeydigsite.item.IngotItem;
import com.holeydigsite.ledger.ComingUpDefs;
import com.holeydigsite.ledger.LedgerData;
import com.holeydigsite.ledger.LedgerDefs;
import com.holeydigsite.ledger.LedgerManager;
import com.holeydigsite.ledger.LedgerNetwork;
import com.holeydigsite.registry.ModDataComponents;
import com.holeydigsite.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import com.holeydigsite.util.GraphicsConfig;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import com.holeydigsite.forge.Metals;
import net.minecraft.network.chat.MutableComponent;
import com.holeydigsite.crate.CrateCollections;
import com.holeydigsite.crate.CrateDefs;
import net.minecraft.network.chat.Style;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The Prospector's Ledger screen.
 * Shows the player's level and renown progress bar, the scrollable reward track with claim buttons,
 * milestones grouped by chapter, the title picker, collections and the Coming Up list.
 */
public class LedgerScreen extends Screen {
    private static final int WIN_W = 420;
    private static final int WIN_H = 216;
    private static final int LIST_TOP_OFFSET = 50;
    private static final int LIST_BOTTOM_OFFSET = 12;
    private static final int ROW_H = 24;
    private static final int MILESTONE_ROW_H = 22;
    private static final int TITLE_ROW_H = 22;
    private static final int HEADER_BTN_H = 16;
    private static final int CLOSE_W = 16;
    private static final int GUIDE_BTN_W = 58;
    // Header, right to left: close button, Field Guide button, renown bar
    private static final int CLOSE_X = WIN_W - 10 - CLOSE_W;
    private static final int GUIDE_BTN_X = CLOSE_X - 2 - GUIDE_BTN_W;
    private static final int BAR_X = 145;
    private static final int GFX_BTN_W = 80;
    private static final int GFX_BTN_X = GUIDE_BTN_X - 2 - GFX_BTN_W;
    private static final int BAR_END = GFX_BTN_X - 4;
    private static final int RECORDS_X = 244;
    private static final int RECORDS_X_NO_CRATES = 190;
    private static final int COMING_UP_X = 294;
    private static final int COMING_UP_X_NO_CRATES = 240;

    private int leftPos;
    private int topPos;
    private int activeTab = 0; // 0 rewards, 1 milestones, 2 titles, 3 collections, 4 records, 5 coming up
    private double scrollTrack = 0;
    private double scrollMilestones = 0;
    private double scrollTitles = 0;
    private double scrollCollections = 0;
    private double scrollComingUp = 0;
    private boolean autoScrolled = false;

    private Button tabTrackBtn;
    private Button tabMilestonesBtn;
    private Button tabTitlesBtn;
    private Button tabCollectionsBtn;
    private Button tabRecordsBtn;
    private Button tabComingUpBtn;
    private Button fieldGuideBtn;
    private Button claimAllBtn;
    private Button graphicsBtn;

    public LedgerScreen() {
        super(Component.translatable("screen.holeydigsite.ledger.title"));
    }

    @Override
    protected void init() {
        super.init();
        this.leftPos = (this.width - WIN_W) / 2;
        this.topPos = (this.height - WIN_H) / 2;

        this.tabTrackBtn = this.addRenderableWidget(Button.builder(
                Component.translatable("screen.holeydigsite.ledger.tab.track"),
                b -> switchTab(0)
        ).bounds(leftPos + 10, topPos + 26, 58, 18).build());

        this.tabMilestonesBtn = this.addRenderableWidget(Button.builder(
                Component.translatable("screen.holeydigsite.ledger.tab.milestones"),
                b -> switchTab(1)
        ).bounds(leftPos + 70, topPos + 26, 80, 18).build());

        this.tabTitlesBtn = this.addRenderableWidget(Button.builder(
                Component.translatable("screen.holeydigsite.ledger.tab.titles"),
                b -> switchTab(2)
        ).bounds(leftPos + 152, topPos + 26, 36, 18).build());

        this.tabCollectionsBtn = this.addRenderableWidget(Button.builder(
                Component.translatable("screen.holeydigsite.ledger.tab.collections"),
                b -> switchTab(3)
        ).bounds(leftPos + 190, topPos + 26, 52, 18).build());

        this.tabRecordsBtn = this.addRenderableWidget(Button.builder(
                Component.translatable("screen.holeydigsite.ledger.tab.records"),
                b -> switchTab(4)
        ).bounds(leftPos + RECORDS_X, topPos + 26, 48, 18).build());

        this.fieldGuideBtn = this.addRenderableWidget(Button.builder(
                Component.translatable("screen.holeydigsite.ledger.field_guide"),
                b -> {
                    com.holeydigsite.guide.FieldGuideNetwork.sendRequestOpenToServer();
                    com.holeydigsite.guide.FieldGuideClientHooks.openScreen();
                }
        ).bounds(leftPos + GUIDE_BTN_X, topPos + 6, GUIDE_BTN_W, HEADER_BTN_H).build());

        this.graphicsBtn = this.addRenderableWidget(Button.builder(graphicsLabel(),
                b -> {
                    cycleGraphics();
                    b.setMessage(graphicsLabel());
                }
        ).bounds(leftPos + GFX_BTN_X, topPos + 6, GFX_BTN_W, HEADER_BTN_H)
                .tooltip(Tooltip.create(Component.translatable("screen.holeydigsite.ledger.graphics.tooltip"))).build());

        this.tabComingUpBtn = this.addRenderableWidget(Button.builder(
                Component.translatable("screen.holeydigsite.ledger.tab.coming_up"),
                b -> switchTab(5)
        ).bounds(leftPos + COMING_UP_X, topPos + 26, 52, 18).build());

        this.addRenderableWidget(Button.builder(
                Component.translatable("screen.holeydigsite.ledger.close"),
                b -> this.onClose()
        ).bounds(leftPos + CLOSE_X, topPos + 6, CLOSE_W, HEADER_BTN_H)
                .tooltip(Tooltip.create(Component.translatable("screen.holeydigsite.close.tooltip"))).build());

        this.claimAllBtn = this.addRenderableWidget(Button.builder(
                Component.translatable("screen.holeydigsite.ledger.claim_all"),
                b -> {
                    PacketDistributor.sendToServer(new LedgerNetwork.ClaimPayload(0));
                    Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                }
        ).bounds(leftPos + WIN_W - 58, topPos + 26, 48, 18).build());

        if (!autoScrolled) {
            autoScrolled = true;
            Player player = Minecraft.getInstance().player;
            if (player != null) {
                LedgerData data = LedgerData.get(player);
                int targetLvl = 1;
                int playerLvl = data.level();
                boolean foundUnclaimed = false;
                for (int l = 1; l <= playerLvl; l++) {
                    if (canClaim(data, player, l)) {
                        targetLvl = l;
                        foundUnclaimed = true;
                        break;
                    }
                }
                if (!foundUnclaimed) {
                    targetLvl = Math.min(LedgerDefs.MAX_LEVEL, Math.max(1, playerLvl));
                }
                int visibleH = WIN_H - LIST_TOP_OFFSET - LIST_BOTTOM_OFFSET;
                int maxScroll = Math.max(0, LedgerDefs.MAX_LEVEL * ROW_H - visibleH);
                this.scrollTrack = Mth.clamp((targetLvl - 2) * ROW_H, 0, maxScroll);
            }
        }
        updateButtons();
    }

    static Component graphicsLabel() {
        return Component.translatable("screen.holeydigsite.ledger.graphics", Component.translatable(
                "screen.holeydigsite.ledger.graphics." + GraphicsConfig.mode().name().toLowerCase(java.util.Locale.ROOT)));
    }

    /** Same steps as the config screen: save, then add or drop the texture packs. */
    static void cycleGraphics() {
        GraphicsConfig.setMode(GraphicsConfig.mode().next());
        PotatoTextures.sync();
    }

    private void switchTab(int tab) {
        this.activeTab = tab;
        updateButtons();
    }

    /** Checks if a level has been reached, is unclaimed, and has all its rewards ready. */
    private static boolean canClaim(LedgerData data, Player player, int lvl) {
        return data.level() >= lvl && !data.isLevelClaimed(lvl)
                && LedgerManager.isLevelReady(LedgerDefs.level(lvl), player.registryAccess());
    }

    private void updateButtons() {
        Player player = Minecraft.getInstance().player;
        LedgerData data = player != null ? LedgerData.get(player) : new LedgerData();
        int doneMs = data.completedMilestones().size();
        int totalMs = LedgerDefs.milestones().size();
        if (this.tabMilestonesBtn != null) {
            this.tabMilestonesBtn.setMessage(Component.translatable("screen.holeydigsite.ledger.tab.milestones_count", doneMs, totalMs));
        }
        boolean hasClaimable = false;
        if (player != null) {
            int lvl = data.level();
            for (int i = 1; i <= lvl; i++) {
                if (canClaim(data, player, i)) {
                    hasClaimable = true;
                    break;
                }
            }
        }
        if (this.claimAllBtn != null) {
            this.claimAllBtn.active = hasClaimable;
        }
        if (this.tabTrackBtn != null) this.tabTrackBtn.active = activeTab != 0;
        if (this.tabMilestonesBtn != null) this.tabMilestonesBtn.active = activeTab != 1;
        if (this.tabTitlesBtn != null) this.tabTitlesBtn.active = activeTab != 2;
        boolean cratesOn = data.cratesOn();
        if (this.tabCollectionsBtn != null) {
            this.tabCollectionsBtn.visible = cratesOn;
            this.tabCollectionsBtn.active = activeTab != 3;
        }
        if (this.tabRecordsBtn != null) {
            this.tabRecordsBtn.setX(leftPos + (cratesOn ? RECORDS_X : RECORDS_X_NO_CRATES));
            this.tabRecordsBtn.active = activeTab != 4;
        }
        if (this.tabComingUpBtn != null) {
            this.tabComingUpBtn.setX(leftPos + (cratesOn ? COMING_UP_X : COMING_UP_X_NO_CRATES));
            this.tabComingUpBtn.active = activeTab != 5;
        }
        if (!cratesOn && activeTab == 3) {
            activeTab = 0;
        }
    }

    @Override
    public void tick() {
        super.tick();
        updateButtons();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);

        Player player = Minecraft.getInstance().player;
        if (player == null) return;
        LedgerData data = LedgerData.get(player);
        LedgerDefs.Curve curve = LedgerDefs.curve();

        // Header with title, level, and renown bar
        String active = data.activeTitle();
        if (active.isEmpty()) {
            g.drawString(this.font, this.title, leftPos + 10, topPos + 9, 0xFFF3D27A, true);
        } else {
            g.drawString(this.font, this.title, leftPos + 10, topPos + 4, 0xFFF3D27A, true);
            g.drawString(this.font, Component.literal("[").append(Component.translatable(LedgerDefs.titleKey(active))).append("]"),
                    leftPos + 10, topPos + 14, 0xFFFFFFFF, true);
        }

        int lvl = data.level();
        int renown = data.renown();
        int prevCum = curve.cumulativeForLevel(lvl);
        int nextCum = lvl < LedgerDefs.MAX_LEVEL ? curve.cumulativeForLevel(lvl + 1) : prevCum;
        int inLevel = renown - prevCum;
        int needForNext = Math.max(1, nextCum - prevCum);
        float progress = lvl >= LedgerDefs.MAX_LEVEL ? 1.0F : Mth.clamp((float) inLevel / needForNext, 0.0F, 1.0F);

        int barX = leftPos + BAR_X;
        int barY = topPos + 8;
        int barW = BAR_END - BAR_X;
        int barH = 12;
        g.fill(barX - 1, barY - 1, barX + barW + 1, barY + barH + 1, 0xFF1A140E);
        g.fill(barX, barY, barX + barW, barY + barH, 0xFF33281E);
        int fillW = (int) (barW * progress);
        if (fillW > 0) {
            g.fill(barX, barY, barX + fillW, barY + barH, 0xFFD49B27);
        }
        Component barLabel = lvl >= LedgerDefs.MAX_LEVEL
                ? Component.translatable("screen.holeydigsite.ledger.header_max", lvl, renown)
                : Component.translatable("screen.holeydigsite.ledger.header_bar", lvl, renown, nextCum);
        g.drawCenteredString(this.font, barLabel, barX + barW / 2, barY + 2, 0xFFFFFFFF);

        long rushMs = RushClient.remainingMillis();
        if (rushMs > 0) {
            long secs = (rushMs + 999) / 1000;
            Component rush = Component.translatable("screen.holeydigsite.ledger.rush", String.format("%d:%02d", secs / 60, secs % 60));
            g.drawCenteredString(this.font, rush, leftPos + WIN_W / 2, Math.max(2, topPos - 11), 0xFFFFD35B);
        }

        // Main list area
        int listX = leftPos + 8;
        int listY = topPos + LIST_TOP_OFFSET;
        int listW = WIN_W - 16;
        int listH = WIN_H - LIST_TOP_OFFSET - LIST_BOTTOM_OFFSET;

        g.fill(listX - 1, listY - 1, listX + listW + 1, listY + listH + 1, 0xFF1A140E);
        g.fill(listX, listY, listX + listW, listY + listH, 0xFF241D16);

        ItemStack hoveredStack = ItemStack.EMPTY;
        List<Component> hoveredLines = null;

        g.enableScissor(listX, listY, listX + listW, listY + listH);
        if (activeTab == 0) {
            TrackHover hover = renderTrackTab(g, player, data, curve, listX, listY, listW, listH, mouseX, mouseY);
            hoveredStack = hover.stack;
            hoveredLines = hover.lines;
        } else if (activeTab == 1) {
            renderMilestonesTab(g, data, curve, listX, listY, listW, listH, mouseX, mouseY);
        } else if (activeTab == 2) {
            renderTitlesTab(g, data, listX, listY, listW, listH, mouseX, mouseY);
        } else if (activeTab == 3) {
            renderCollectionsTab(g, player, data, listX, listY, listW, listH);
        } else if (activeTab == 4) {
            renderRecordsTab(g, player, data, listX, listY, listW, listH, mouseX, mouseY);
        } else {
            renderComingUpTab(g, listX, listY, listW, listH);
        }
        g.disableScissor();

        if (hoveredLines != null && !hoveredLines.isEmpty()) {
            g.renderComponentTooltip(this.font, hoveredLines, mouseX, mouseY);
        } else if (!hoveredStack.isEmpty()) {
            g.renderTooltip(this.font, hoveredStack, mouseX, mouseY);
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderTransparentBackground(g);
        // Outer ledger background frame
        g.fill(leftPos - 2, topPos - 2, leftPos + WIN_W + 2, topPos + WIN_H + 2, 0xFF140F0A);
        g.fill(leftPos, topPos, leftPos + WIN_W, topPos + WIN_H, 0xFF3B2E22);
        g.fill(leftPos + 2, topPos + 2, leftPos + WIN_W - 2, topPos + WIN_H - 2, 0xFF2D2218);
    }

    /** Tracks what the mouse is hovering over in the reward track. */
    private record TrackHover(ItemStack stack, List<Component> lines) {}

    private TrackHover renderTrackTab(GuiGraphics g, Player player, LedgerData data, LedgerDefs.Curve curve,
                                      int listX, int listY, int listW, int listH, int mouseX, int mouseY) {
        ItemStack hovered = ItemStack.EMPTY;
        List<Component> hoveredLines = null;
        int playerLvl = data.level();
        int totalH = LedgerDefs.MAX_LEVEL * ROW_H;
        int maxScroll = Math.max(0, totalH - listH);
        scrollTrack = Mth.clamp(scrollTrack, 0, maxScroll);
        boolean mouseInList = mouseX >= listX && mouseX < listX + listW && mouseY >= listY && mouseY < listY + listH;

        for (int lvl = 1; lvl <= LedgerDefs.MAX_LEVEL; lvl++) {
            int rowY = listY + (lvl - 1) * ROW_H - (int) scrollTrack;
            if (rowY + ROW_H < listY || rowY > listY + listH) continue;

            LedgerDefs.LevelDef def = LedgerDefs.level(lvl);
            boolean ready = LedgerManager.isLevelReady(def, player.registryAccess());
            boolean reached = playerLvl >= lvl;
            boolean claimed = data.isLevelClaimed(lvl);
            int bg = claimed ? 0xFF233022 : (reached && ready ? 0xFF3E311B : (lvl % 2 == 0 ? 0xFF282019 : 0xFF231C15));
            g.fill(listX + 1, rowY + 1, listX + listW - 7, rowY + ROW_H - 1, bg);

            // Level number and cumulative renown
            int lvlColor = claimed ? 0xFF68D868 : (reached ? 0xFFFFD35B : 0xFF888078);
            String lvlStr = String.format(java.util.Locale.ROOT, "L%02d", lvl);
            g.drawString(this.font, lvlStr, listX + 5, rowY + 4, lvlColor, false);
            String reqStr = curve.cumulativeForLevel(lvl) + "R";
            g.drawString(this.font, reqStr, listX + 5, rowY + 13, 0xFF7A7067, false);

            int iconX = listX + 34;
            if (ready) {
                List<ItemStack> icons = buildDisplayStacks(def, curve);
                for (ItemStack icon : icons) {
                    g.renderItem(icon, iconX, rowY + 4);
                    g.renderItemDecorations(this.font, icon, iconX, rowY + 4);
                    if (mouseInList && mouseX >= iconX && mouseX < iconX + 16 && mouseY >= rowY + 4 && mouseY < rowY + 20) {
                        hovered = icon;
                    }
                    iconX += 18;
                }
            }

            // Wrapped summary text with overflow going to the tooltip
            int textX = Math.max(listX + 74, iconX + 4);
            int maxTextW = Math.max(40, listW - (textX - listX) - 72);
            int textColor = reached ? 0xFFEAE2D6 : 0xFF9E9489;
            if (!ready) {
                g.drawString(this.font, Component.translatable("screen.holeydigsite.ledger.coming_soon_long"), textX, rowY + 8, 0xFF9E9489, false);
            } else {
                List<String> parts = buildLevelParts(def, curve, player);
                List<String> lines = wrapParts(parts, maxTextW);
                boolean overflow = lines.size() > 2;
                int n = Math.min(2, lines.size());
                int firstY = n == 1 ? rowY + 8 : rowY + 3;
                for (int i = 0; i < n; i++) {
                    String line = lines.get(i);
                    if (overflow && i == 1) {
                        line = ellipsize(line, maxTextW);
                    }
                    g.drawString(this.font, line, textX, firstY + i * 10, textColor, false);
                }
                if (overflow && mouseInList && mouseX >= textX && mouseX < textX + maxTextW && mouseY >= rowY && mouseY < rowY + ROW_H) {
                    hoveredLines = new ArrayList<>();
                    hoveredLines.add(Component.literal("L" + lvl).withStyle(ChatFormatting.GOLD));
                    for (String part : parts) {
                        hoveredLines.add(Component.literal(part).withStyle(ChatFormatting.GRAY));
                    }
                }
            }

            // Claim button and status on the right
            int btnX = listX + listW - 56;
            int btnY = rowY + 4;
            int btnW = 48;
            int btnH = 16;
            if (claimed) {
                g.drawCenteredString(this.font, Component.translatable("screen.holeydigsite.ledger.claimed"), btnX + btnW / 2, btnY + 4, 0xFF68D868);
            } else if (!ready) {
                Component soon = Component.translatable("screen.holeydigsite.ledger.coming_soon");
                g.drawString(this.font, soon, listX + listW - 10 - this.font.width(soon), btnY + 4, 0xFFB0A090, false);
            } else if (reached) {
                boolean hoverBtn = mouseInList && mouseX >= btnX && mouseX < btnX + btnW && mouseY >= btnY && mouseY < btnY + btnH;
                g.fill(btnX, btnY, btnX + btnW, btnY + btnH, hoverBtn ? 0xFFE5AC39 : 0xFFB8831E);
                g.fill(btnX + 1, btnY + 1, btnX + btnW - 1, btnY + btnH - 1, hoverBtn ? 0xFF5A4214 : 0xFF3E2D0D);
                g.drawCenteredString(this.font, Component.translatable("screen.holeydigsite.ledger.claim"), btnX + btnW / 2, btnY + 4, 0xFFFFE599);
            } else {
                g.drawCenteredString(this.font, Component.translatable("screen.holeydigsite.ledger.locked"), btnX + btnW / 2, btnY + 4, 0xFF6E655F);
            }
        }

        renderScrollbar(g, listX + listW - 5, listY, listH, scrollTrack, maxScroll);
        return new TrackHover(hovered, hoveredLines);
    }

    private List<ItemStack> buildDisplayStacks(LedgerDefs.LevelDef def, LedgerDefs.Curve curve) {
        List<ItemStack> out = new ArrayList<>();
        if (def == null) return out;
        int ingotGrams = (int) Math.round(curve.rewardIngotGrams());
        for (LedgerDefs.RewardEntry r : def.rewards()) {
            if (r.item().isPresent()) {
                Optional<Item> opt = BuiltInRegistries.ITEM.getOptional(r.item().get());
                if (opt.isPresent() && opt.get() != Items.AIR) {
                    ItemStack s = new ItemStack(opt.get(), Math.min(64, r.count()));
                    r.clumpTier().ifPresent(t -> s.set(ModDataComponents.CLUMP_TIER.get(), t));
                    if (opt.get() instanceof IngotItem) {
                        s.set(ModDataComponents.WEIGHT.get(), ingotGrams);
                    }
                    out.add(s);
                }
            } else if (r.blueprint().isPresent()) {
                Optional<Item> opt = BuiltInRegistries.ITEM.getOptional(r.blueprint().get());
                if (opt.isPresent() && opt.get() != Items.AIR) {
                    out.add(BlueprintItem.of(opt.get(), r.count()));
                }
            } else if (r.skin().isPresent()) {
                out.add(com.holeydigsite.skin.SkinKitItem.of(r.skin().get(), com.holeydigsite.skin.SkinDefs.DRILL,
                        com.holeydigsite.skin.SkinWear.FRESH, Math.min(64, Math.max(1, r.count()))));
            }
        }
        if (def.coins().isPresent()) {
            int copper = curve.coinCopper(def.coins().get());
            List<ItemStack> coins = Selling.coins(copper);
            out.add(coins.isEmpty() ? new ItemStack(ModItems.COPPER_COIN.get()) : coins.get(0).copy());
        }
        return out;
    }

    /** Builds a list of descriptions for each reward in a level. */
    private List<String> buildLevelParts(LedgerDefs.LevelDef def, LedgerDefs.Curve curve, Player player) {
        List<String> parts = new ArrayList<>();
        if (def == null) return parts;
        for (LedgerDefs.RewardEntry r : def.rewards()) {
            if (r.item().isPresent()) {
                Optional<Item> opt = BuiltInRegistries.ITEM.getOptional(r.item().get());
                if (opt.isPresent()) {
                    ItemStack st = new ItemStack(opt.get());
                    r.clumpTier().ifPresent(t -> st.set(ModDataComponents.CLUMP_TIER.get(), t));
                    if (opt.get() instanceof IngotItem) {
                        st.set(ModDataComponents.WEIGHT.get(), (int) Math.round(curve.rewardIngotGrams()));
                    }
                    String name = st.getHoverName().getString();
                    parts.add(r.count() > 1 ? name + " x" + r.count() : name);
                }
            } else if (r.blueprint().isPresent()) {
                Optional<Item> opt = BuiltInRegistries.ITEM.getOptional(r.blueprint().get());
                opt.ifPresent(item -> parts.add(BlueprintItem.of(item).getHoverName().getString()));
            } else if (r.skin().isPresent()) {
                parts.add(com.holeydigsite.skin.SkinKitItem.of(r.skin().get(), com.holeydigsite.skin.SkinDefs.DRILL,
                        com.holeydigsite.skin.SkinWear.FRESH, 1).getHoverName().getString());
            }
        }
        def.coins().ifPresent(c -> parts.add("+" + Selling.format(curve.coinCopper(c)).getString()));
        def.title().ifPresent(t -> parts.add(Component.translatable("screen.holeydigsite.ledger.title_reward",
                Component.translatable(LedgerDefs.titleKey(t))).getString()));
        return parts;
    }

    /** Packs reward parts into lines fitting within the maximum width. */
    private List<String> wrapParts(List<String> parts, int maxW) {
        List<String> lines = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) {
            String piece = parts.get(i) + (i < parts.size() - 1 ? "," : "");
            String candidate = cur.length() == 0 ? piece : cur + " " + piece;
            if (this.font.width(candidate) <= maxW) {
                cur = new StringBuilder(candidate);
                continue;
            }
            if (cur.length() > 0) {
                lines.add(cur.toString());
                cur = new StringBuilder();
            }
            if (this.font.width(piece) <= maxW) {
                cur.append(piece);
            } else {
                List<net.minecraft.network.chat.FormattedText> split = this.font.getSplitter().splitLines(piece, maxW, Style.EMPTY);
                for (int k = 0; k < split.size(); k++) {
                    if (k < split.size() - 1) {
                        lines.add(split.get(k).getString());
                    } else {
                        cur.append(split.get(k).getString());
                    }
                }
            }
        }
        if (cur.length() > 0) {
            lines.add(cur.toString());
        }
        return lines;
    }

    /** Shortens a line with ellipsis to fit within the maximum width. */
    private String ellipsize(String line, int maxW) {
        String s = line;
        while (!s.isEmpty() && this.font.width(s + "...") > maxW) {
            int cut = s.lastIndexOf(' ');
            s = cut > 0 ? s.substring(0, cut) : "";
        }
        return s.isEmpty() ? "..." : s + "...";
    }

    private void renderMilestonesTab(GuiGraphics g, LedgerData data, LedgerDefs.Curve curve,
                                     int listX, int listY, int listW, int listH, int mouseX, int mouseY) {
        List<MilestoneRow> rows = buildMilestoneRows(data, curve);
        int totalH = rows.size() * MILESTONE_ROW_H;
        int maxScroll = Math.max(0, totalH - listH);
        scrollMilestones = Mth.clamp(scrollMilestones, 0, maxScroll);

        for (int i = 0; i < rows.size(); i++) {
            int rowY = listY + i * MILESTONE_ROW_H - (int) scrollMilestones;
            if (rowY + MILESTONE_ROW_H < listY || rowY > listY + listH) continue;
            MilestoneRow row = rows.get(i);
            if (row.header != null) {
                g.fill(listX + 1, rowY + 2, listX + listW - 7, rowY + MILESTONE_ROW_H - 1, 0xFF35281C);
                g.drawString(this.font, row.header, listX + 6, rowY + 7, 0xFFF3D27A, true);
            } else if (row.milestone != null) {
                LedgerDefs.Milestone m = row.milestone;
                boolean done = data.isMilestoneCompleted(m.id());
                int bg = done ? 0xFF212E20 : (i % 2 == 0 ? 0xFF282019 : 0xFF231C15);
                g.fill(listX + 1, rowY + 1, listX + listW - 7, rowY + MILESTONE_ROW_H - 1, bg);
                String mark = done ? "[✓]" : "[ ]";
                g.drawString(this.font, mark, listX + 5, rowY + 3, done ? 0xFF68D868 : 0xFF7A7067, false);
                String title = Component.translatable(m.titleKey()).getString();
                g.drawString(this.font, title, listX + 26, rowY + 2, done ? 0xFFA8F0A8 : 0xFFEAE2D6, false);
                String hint = Component.translatable(m.hintKey()).getString();
                g.drawString(this.font, this.font.plainSubstrByWidth(hint, listW - 75), listX + 26, rowY + 12, 0xFF9E9489, false);
                String ren = "+" + m.renown() + " R";
                g.drawString(this.font, ren, listX + listW - 10 - this.font.width(ren), rowY + 7, done ? 0xFF68D868 : 0xFFFFD35B, false);
            } else if (row.ongoingLine != null) {
                g.fill(listX + 1, rowY + 1, listX + listW - 7, rowY + MILESTONE_ROW_H - 1, 0xFF261F18);
                g.drawString(this.font, row.ongoingLine, listX + 8, rowY + 7, 0xFFD8CFC2, false);
            }
        }

        renderScrollbar(g, listX + listW - 5, listY, listH, scrollMilestones, maxScroll);
    }

    private record MilestoneRow(Component header, LedgerDefs.Milestone milestone, Component ongoingLine) {}

    private List<MilestoneRow> buildMilestoneRows(LedgerData data, LedgerDefs.Curve curve) {
        List<MilestoneRow> rows = new ArrayList<>();
        for (String ch : LedgerDefs.CHAPTER_ORDER) {
            List<LedgerDefs.Milestone> list = LedgerDefs.milestonesForChapter(ch);
            if (list.isEmpty()) continue;
            long doneCount = list.stream().filter(m -> data.isMilestoneCompleted(m.id())).count();
            MutableComponent hdr = Component.translatable("ledger.holeydigsite.chapter." + ch)
                    .append(Component.literal(" (" + doneCount + "/" + list.size() + ")").withStyle(ChatFormatting.GRAY));
            rows.add(new MilestoneRow(hdr, null, null));
            for (LedgerDefs.Milestone m : list) {
                rows.add(new MilestoneRow(null, m, null));
            }
        }
        rows.add(new MilestoneRow(Component.translatable("screen.holeydigsite.ledger.ongoing_header"), null, null));
        rows.add(new MilestoneRow(null, null, Component.translatable("screen.holeydigsite.ledger.ongoing.pan_sluice",
                data.panRenown(), curve.pan().cap(), data.sluiceRenown(), curve.sluice().cap())));
        rows.add(new MilestoneRow(null, null, Component.translatable("screen.holeydigsite.ledger.ongoing.farm_smith",
                data.harvestRenown(), curve.harvest().cap(), data.smithRenown(), curve.smith().cap())));
        rows.add(new MilestoneRow(null, null, Component.translatable("screen.holeydigsite.ledger.ongoing.sell",
                data.sellRenown(), curve.sell().cap(), Selling.format(data.lifetimeCopper()))));
        rows.add(new MilestoneRow(null, null, Component.translatable("screen.holeydigsite.ledger.ongoing.contract",
                data.contractRenown(), curve.contract().cap(), data.contracts().completed())));
        if (this.minecraft != null && this.minecraft.player != null) {
            var chips = com.holeydigsite.event.OpalChips.get(this.minecraft.player);
            if (!chips.active().isEmpty()) {
                rows.add(new MilestoneRow(null, null, Component.translatable("screen.holeydigsite.ledger.ongoing.chips",
                        chips.balance(chips.active()), chips.earned(chips.active()))));
            }
        }
        return rows;
    }

    // Titles tab rendering

    /** Gets the title ID for a given row index. */
    private static String titleAtRow(int row) {
        if (row == 0) return "";
        List<String> titles = LedgerDefs.allTitles();
        return row - 1 < titles.size() ? titles.get(row - 1) : null;
    }

    /** Gets the level required to unlock a specific title. */
    private static int levelOfTitle(String id) {
        for (int l = 1; l <= LedgerDefs.MAX_LEVEL; l++) {
            LedgerDefs.LevelDef def = LedgerDefs.level(l);
            if (def != null && def.title().isPresent() && def.title().get().equals(id)) {
                return l;
            }
        }
        return 0;
    }

    private void renderTitlesTab(GuiGraphics g, LedgerData data, int listX, int listY, int listW, int listH, int mouseX, int mouseY) {
        int rows = 1 + LedgerDefs.allTitles().size();
        int totalH = rows * TITLE_ROW_H;
        int maxScroll = Math.max(0, totalH - listH);
        scrollTitles = Mth.clamp(scrollTitles, 0, maxScroll);
        String chosen = data.activeTitle();
        boolean mouseInList = mouseX >= listX && mouseX < listX + listW && mouseY >= listY && mouseY < listY + listH;

        for (int i = 0; i < rows; i++) {
            int rowY = listY + i * TITLE_ROW_H - (int) scrollTitles;
            if (rowY + TITLE_ROW_H < listY || rowY > listY + listH) continue;
            String id = titleAtRow(i);
            boolean none = id.isEmpty();
            boolean unlocked = none || data.hasTitle(id);
            boolean selected = none ? chosen.isEmpty() : chosen.equals(id);
            boolean hover = unlocked && mouseInList && mouseX < listX + listW - 7 && mouseY >= rowY && mouseY < rowY + TITLE_ROW_H;

            int bg = selected ? 0xFF3E311B : (hover ? 0xFF332A1E : (i % 2 == 0 ? 0xFF282019 : 0xFF231C15));
            g.fill(listX + 1, rowY + 1, listX + listW - 7, rowY + TITLE_ROW_H - 1, bg);
            if (selected) {
                g.fill(listX + 1, rowY + 1, listX + 3, rowY + TITLE_ROW_H - 1, 0xFFD49B27);
            }

            Component name = none ? Component.translatable("screen.holeydigsite.ledger.title_none")
                    : Component.translatable(LedgerDefs.titleKey(id));
            g.drawString(this.font, name, listX + 10, rowY + 3, unlocked ? (selected ? 0xFFFFD35B : 0xFFEAE2D6) : 0xFF77706A, false);
            Component hint;
            if (none) {
                hint = Component.translatable("screen.holeydigsite.ledger.title_none.hint");
            } else if (unlocked) {
                hint = Component.translatable("screen.holeydigsite.ledger.title_hint", name);
            } else if (LedgerDefs.isCrateTitle(id)) {
                hint = Component.translatable("screen.holeydigsite.ledger.title_crate");
            } else if (LedgerDefs.isContractTitle(id)) {
                hint = Component.translatable("screen.holeydigsite.ledger.title_contract");
            } else {
                int lvl = levelOfTitle(id);
                hint = Component.translatable("screen.holeydigsite.ledger.title_locked", lvl);
            }
            g.drawString(this.font, this.font.plainSubstrByWidth(hint.getString(), listW - 90), listX + 10, rowY + 12,
                    unlocked ? 0xFF9E9489 : 0xFF6A645E, false);
            if (selected) {
                g.drawString(this.font, Component.translatable("screen.holeydigsite.ledger.title_selected"),
                        listX + listW - 14 - this.font.width(Component.translatable("screen.holeydigsite.ledger.title_selected")),
                        rowY + 7, 0xFF68D868, false);
            } else if (!unlocked) {
                g.drawString(this.font, Component.translatable("screen.holeydigsite.ledger.locked"),
                        listX + listW - 14 - this.font.width(Component.translatable("screen.holeydigsite.ledger.locked")),
                        rowY + 7, 0xFF6E655F, false);
            }
        }

        renderScrollbar(g, listX + listW - 5, listY, listH, scrollTitles, maxScroll);
    }

    // Collections tab rendering

    private static final int COLLECTION_ROW_H = 13;

    private void renderCollectionsTab(GuiGraphics g, Player player, LedgerData data, int listX, int listY, int listW, int listH) {
        List<CrateDefs.CrateTier> tiers = CrateCollections.shown();
        int rows = 0;
        for (CrateDefs.CrateTier t : tiers) rows += 1 + CrateCollections.total(t);
        int totalH = rows * COLLECTION_ROW_H + 4;
        int maxScroll = Math.max(0, totalH - listH);
        scrollCollections = Mth.clamp(scrollCollections, 0, maxScroll);
        int y = listY + 2 - (int) scrollCollections;
        for (CrateDefs.CrateTier t : tiers) {
            Component head = Component.translatable(t.name()).append("  " + CrateCollections.have(player, t) + " / " + CrateCollections.total(t));
            g.fill(listX + 1, y, listX + listW - 7, y + COLLECTION_ROW_H - 1, 0xFF3E311B);
            g.drawString(this.font, head, listX + 8, y + 2, 0xFFFFD35B, false);
            y += COLLECTION_ROW_H;
            for (String r : CrateDefs.RARITIES) {
                for (CrateDefs.Entry e : t.pool(r)) {
                    boolean has = CrateCollections.has(player, t.id(), e);
                    int colour = 0xFF000000 | rarityColour(r);
                    g.drawString(this.font, Component.translatable("rarity.holeydigsite." + r), listX + 16, y + 2, colour, false);
                    g.drawString(this.font, CrateCollections.entryName(e), listX + 80, y + 2, has ? colour : 0xFF77706A, false);
                    Component state = Component.translatable(has ? "screen.holeydigsite.ledger.collection_have" : "screen.holeydigsite.ledger.collection_missing");
                    g.drawString(this.font, state, listX + listW - 14 - this.font.width(state), y + 2, has ? 0xFF68D868 : 0xFF6E655F, false);
                    y += COLLECTION_ROW_H;
                }
            }
        }
        if (tiers.isEmpty()) {
            g.drawString(this.font, Component.translatable("screen.holeydigsite.ledger.collection_none"), listX + 8, listY + 6, 0xFF9E9489, false);
        }
        renderScrollbar(g, listX + listW - 5, listY, listH, scrollCollections, maxScroll);
    }

    // Coming Up tab rendering

    private void renderComingUpTab(GuiGraphics g, int listX, int listY, int listW, int listH) {
        List<ComingUpDefs.Entry> entries = ComingUpDefs.entries();
        int textX = listX + 10;
        int wrapW = listW - 24;
        List<List<net.minecraft.util.FormattedCharSequence>> descs = new ArrayList<>();
        int totalH = 4;
        for (ComingUpDefs.Entry e : entries) {
            List<net.minecraft.util.FormattedCharSequence> lines = this.font.split(Component.translatable(e.descriptionKey()), wrapW);
            descs.add(lines);
            totalH += entryHeight(lines.size()) + 2;
        }
        if (entries.isEmpty()) totalH += 16;
        totalH += 16;
        int maxScroll = Math.max(0, totalH - listH);
        scrollComingUp = Mth.clamp(scrollComingUp, 0, maxScroll);

        int y = listY + 4 - (int) scrollComingUp;
        for (int i = 0; i < entries.size(); i++) {
            ComingUpDefs.Entry e = entries.get(i);
            List<net.minecraft.util.FormattedCharSequence> lines = descs.get(i);
            int h = entryHeight(lines.size());
            g.fill(listX + 1, y, listX + listW - 7, y + h, i % 2 == 0 ? 0xFF282019 : 0xFF231C15);

            Component name = Component.translatable(e.nameKey());
            g.drawString(this.font, name, textX, y + 4, 0xFFEAE2D6, false);
            boolean working = e.status() == ComingUpDefs.Status.IN_THE_WORKS;
            Component tag = Component.translatable(working
                    ? "screen.holeydigsite.ledger.coming_up.in_the_works"
                    : "screen.holeydigsite.ledger.coming_up.planned");
            int tagX = textX + this.font.width(name) + 6;
            int tagW = this.font.width(tag) + 6;
            g.fill(tagX, y + 2, tagX + tagW, y + 13, working ? 0xFFD49B27 : 0xFF5A4E44);
            g.fill(tagX + 1, y + 3, tagX + tagW - 1, y + 12, working ? 0xFF4A3510 : 0xFF2E2620);
            g.drawString(this.font, tag, tagX + 3, y + 4, working ? 0xFFFFD35B : 0xFF9E9489, false);

            int lineY = y + 15;
            for (net.minecraft.util.FormattedCharSequence line : lines) {
                g.drawString(this.font, line, textX, lineY, 0xFFC8BEB2, false);
                lineY += 10;
            }
            y += h + 2;
        }
        if (entries.isEmpty()) {
            g.drawString(this.font, Component.translatable("screen.holeydigsite.ledger.coming_up.empty"), textX, y + 4, 0xFF9E9489, false);
            y += 16;
        }
        g.drawString(this.font, Component.translatable("screen.holeydigsite.ledger.coming_up.footer"), textX, y + 4, 0xFF7A7067, false);

        renderScrollbar(g, listX + listW - 5, listY, listH, scrollComingUp, maxScroll);
    }

    private static int entryHeight(int descLines) {
        return 15 + 10 * Math.max(1, descLines) + 2;
    }

    private static int rarityColour(String rarity) {
        return switch (rarity) {
            case "rare" -> 0x6F8FFF;
            case "epic" -> 0xC77DFF;
            case "legendary" -> 0xFFB830;
            default -> 0xEAE2D6;
        };
    }

    private void renderScrollbar(GuiGraphics g, int x, int y, int h, double scroll, int maxScroll) {
        g.fill(x, y, x + 4, y + h, 0xFF16110C);
        if (maxScroll <= 0) {
            g.fill(x, y, x + 4, y + h, 0xFF5A4938);
            return;
        }
        int thumbH = Math.max(16, (int) ((double) h * h / (h + maxScroll)));
        int thumbY = y + (int) ((h - thumbH) * (scroll / maxScroll));
        g.fill(x, thumbY, x + 4, thumbY + thumbH, 0xFF9C8265);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int step = 24;
        if (activeTab == 0) {
            scrollTrack -= scrollY * step;
        } else if (activeTab == 1) {
            scrollMilestones -= scrollY * step;
        } else if (activeTab == 3) {
            scrollCollections -= scrollY * step;
        } else if (activeTab == 5) {
            scrollComingUp -= scrollY * step;
        } else {
            scrollTitles -= scrollY * step;
        }
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        int listX = leftPos + 8;
        int listY = topPos + LIST_TOP_OFFSET;
        int listW = WIN_W - 16;
        int listH = WIN_H - LIST_TOP_OFFSET - LIST_BOTTOM_OFFSET;
        boolean inList = mouseX >= listX && mouseX < listX + listW && mouseY >= listY && mouseY < listY + listH;
        Player player = Minecraft.getInstance().player;
        if (button != 0 || !inList || player == null) {
            return false;
        }
        LedgerData data = LedgerData.get(player);
        if (activeTab == 0) {
            for (int lvl = 1; lvl <= LedgerDefs.MAX_LEVEL; lvl++) {
                int rowY = listY + (lvl - 1) * ROW_H - (int) scrollTrack;
                int btnX = listX + listW - 56;
                int btnY = rowY + 4;
                if (mouseX >= btnX && mouseX < btnX + 48 && mouseY >= btnY && mouseY < btnY + 16) {
                    if (canClaim(data, player, lvl)) {
                        PacketDistributor.sendToServer(new LedgerNetwork.ClaimPayload(lvl));
                        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                        return true;
                    }
                }
            }
        } else if (activeTab == 2) {
            int row = (int) ((mouseY - listY + scrollTitles) / TITLE_ROW_H);
            String id = titleAtRow(row);
            if (id != null && mouseX < listX + listW - 7 && (id.isEmpty() || data.hasTitle(id))) {
                PacketDistributor.sendToServer(new LedgerNetwork.SelectTitlePayload(id));
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                return true;
            }
        }
        return false;
    }

    private void renderRecordsTab(GuiGraphics g, Player player, LedgerData data,
                                  int listX, int listY, int listW, int listH, int mouseX, int mouseY) {
        int colW = (listW - 24) / 2;
        int rowH = 46;
        int startY = listY + 8;

        record RecordCard(Component title, Component value, ItemStack icon) {}

        // 1. Heaviest gem
        ItemStack gemStack = ItemStack.EMPTY;
        Component gemVal;
        if (data.heaviestGemGrams() > 0) {
            Item item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(ResourceLocation.tryParse(data.heaviestGemKind()));
            if (item == Items.AIR) item = ModItems.RUBY_LARGE.get();
            gemStack = new ItemStack(item);
            gemVal = Component.literal(item.getName(gemStack).getString() + ", " + data.heaviestGemGrams() + " g");
        } else {
            gemStack = new ItemStack(ModItems.RUBY_LARGE.get());
            gemVal = Component.translatable("screen.holeydigsite.ledger.record.none");
        }

        // 2. Heaviest chunk
        ItemStack chunkStack = ItemStack.EMPTY;
        Component chunkVal;
        if (data.heaviestChunkGrams() > 0) {
            Item item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(ResourceLocation.tryParse(data.heaviestChunkKind()));
            if (item == Items.AIR) item = ModItems.FOLKIRON_CHUNK_LARGE.get();
            chunkStack = new ItemStack(item);
            chunkVal = Component.literal(item.getName(chunkStack).getString() + ", " + data.heaviestChunkGrams() + " g");
        } else {
            chunkStack = new ItemStack(ModItems.FOLKIRON_CHUNK_LARGE.get());
            chunkVal = Component.translatable("screen.holeydigsite.ledger.record.none");
        }

        // 3. Heaviest ingot poured
        ItemStack ingotStack = ItemStack.EMPTY;
        Component ingotVal;
        if (data.heaviestIngotGrams() > 0) {
            ResourceLocation mat = ResourceLocation.tryParse(data.heaviestIngotMetal());
            ingotStack = mat != null ? Metals.ingot(mat, data.heaviestIngotGrams()) : new ItemStack(ModItems.FOLKIRON_INGOT.get());
            if (ingotStack.isEmpty()) ingotStack = new ItemStack(ModItems.FOLKIRON_INGOT.get());
            Component matName = mat != null ? Metals.name(mat) : Component.empty();
            String nameStr = matName.getString();
            ingotVal = Component.literal(nameStr.isEmpty() ? data.heaviestIngotGrams() + " g" : nameStr + ", " + data.heaviestIngotGrams() + " g");
        } else {
            ingotStack = new ItemStack(ModItems.FOLKIRON_INGOT.get());
            ingotVal = Component.translatable("screen.holeydigsite.ledger.record.none");
        }

        // 4. Biggest single sale
        ItemStack saleStack = new ItemStack(ModItems.GOLD_COIN.get());
        Component saleVal = data.biggestSaleCopper() > 0
                ? Selling.format(data.biggestSaleCopper())
                : Component.translatable("screen.holeydigsite.ledger.record.none");

        // 5. Most coins in one day
        ItemStack dayStack = new ItemStack(ModItems.GOLD_COIN.get());
        Component dayVal = data.mostCoinsDayCopper() > 0
                ? Selling.format(data.mostCoinsDayCopper())
                : Component.translatable("screen.holeydigsite.ledger.record.none");

        // 6. Flawless gems found
        ItemStack flawlessStack = new ItemStack(ModItems.RUBY_LARGE.get());
        flawlessStack.set(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        Component flawlessVal = Component.literal(Integer.toString(data.flawlessGemsFound()));

        RecordCard[] cards = new RecordCard[]{
                new RecordCard(Component.translatable("screen.holeydigsite.ledger.record.heaviest_gem"), gemVal, gemStack),
                new RecordCard(Component.translatable("screen.holeydigsite.ledger.record.heaviest_chunk"), chunkVal, chunkStack),
                new RecordCard(Component.translatable("screen.holeydigsite.ledger.record.heaviest_ingot"), ingotVal, ingotStack),
                new RecordCard(Component.translatable("screen.holeydigsite.ledger.record.biggest_sale"), saleVal, saleStack),
                new RecordCard(Component.translatable("screen.holeydigsite.ledger.record.most_coins_day"), dayVal, dayStack),
                new RecordCard(Component.translatable("screen.holeydigsite.ledger.record.flawless_gems"), flawlessVal, flawlessStack)
        };

        for (int i = 0; i < cards.length; i++) {
            int col = i % 2;
            int row = i / 2;
            int cx = listX + 8 + col * (colW + 8);
            int cy = startY + row * (rowH + 8);

            // Card background and border
            g.fill(cx, cy, cx + colW, cy + rowH, 0xFF282019);
            g.fill(cx, cy, cx + colW, cy + 1, 0xFF3D3126);
            g.fill(cx, cy + rowH - 1, cx + colW, cy + rowH, 0xFF1B1510);
            g.fill(cx, cy, cx + 1, cy + rowH, 0xFF3D3126);
            g.fill(cx + colW - 1, cy, cx + colW, cy + rowH, 0xFF1B1510);

            RecordCard card = cards[i];
            int iconX = cx + 8;
            int iconY = cy + 13;
            g.renderFakeItem(card.icon, iconX, iconY);
            g.renderItemDecorations(this.font, card.icon, iconX, iconY);

            int textX = cx + 32;
            g.drawString(this.font, card.title, textX, cy + 9, 0xFFF3D27A, false);
            g.drawString(this.font, card.value, textX, cy + 24, 0xFFEAE2D6, false);
        }
    }

}
