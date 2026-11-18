package com.holeydigsite.util;

import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Client config ({@code holeydigsite-client.toml}): how much of the mod's own detail gets drawn. Lives outside
 * {@code client/} because block classes ask it from {@code animateTick}; only the client ever loads it, so a dedicated
 * server and GameTests see the Normal numbers.
 */
public final class GraphicsConfig {
    private GraphicsConfig() {}

    public enum Mode {
        /** Weak PCs: items on belts and machines only up close, simple item models, a third of the ambient particles. */
        POTATO(12, 0, 1.0 / 3.0),
        NORMAL(24, 8, 1.0),
        /** Strong PCs: everything drawn at full detail as far as vanilla draws block entities. */
        CINEMATIC(64, 64, 1.0);

        /** Blocks from the camera within which items on belts, sluices and pads and moving machine parts are drawn. */
        public final double itemRange;
        /** Within this many blocks, items on belts use their full model; further out a cheaper flat one. */
        public final double detailRange;
        /** Share of ambient block particles (smoke, sparks, splashes from working machines) that are spawned. */
        public final double particleChance;

        /** The next setting in the cycle Potato, Normal, Cinematic, back to Potato. */
        public Mode next() {
            Mode[] all = values();
            return all[(ordinal() + 1) % all.length];
        }

        Mode(double itemRange, double detailRange, double particleChance) {
            this.itemRange = itemRange;
            this.detailRange = detailRange;
            this.particleChance = particleChance;
        }
    }

    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.EnumValue<Mode> GRAPHICS;
    public static final ModConfigSpec.BooleanValue LOW_FPS_HINT;
    public static final ModConfigSpec.BooleanValue LOW_FPS_HINT_SHOWN;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        GRAPHICS = b.comment(
                        "How much Holey Digsite detail is drawn.",
                        "POTATO: for weak PCs. Belt and machine items only up close, simple item models, fewer particles.",
                        "NORMAL: the default.",
                        "CINEMATIC: for strong PCs. Full detail as far as the game draws block entities.")
                .translation("holeydigsite.configuration.graphics")
                .defineEnum("graphics", Mode.NORMAL);
        LOW_FPS_HINT = b.comment("Show a one-time tip about Graphics: Potato when the frame rate stays low.")
                .translation("holeydigsite.configuration.lowFpsHint")
                .define("lowFpsHint", true);
        LOW_FPS_HINT_SHOWN = b.comment("Set by the game once the tip has been shown.")
                .translation("holeydigsite.configuration.lowFpsHintShown")
                .define("lowFpsHintShown", false);
        SPEC = b.build();
    }

    public static Mode mode() {
        return SPEC.isLoaded() ? GRAPHICS.get() : Mode.NORMAL;
    }

    /** Changes the graphics setting and saves the config file. */
    public static void setMode(Mode mode) {
        GRAPHICS.set(mode);
        SPEC.save();
    }

    /** Whether the extra Cinematic effects (particles, glints, shadows, tumbling) are drawn. */
    public static boolean cinematic() {
        return mode() == Mode.CINEMATIC;
    }

    public static double itemRange() {
        return mode().itemRange;
    }

    public static double detailRange() {
        return mode().detailRange;
    }

    /** Whether one ambient particle burst should be spawned this time. */
    public static boolean particle(RandomSource random) {
        double chance = mode().particleChance;
        return chance >= 1.0 || random.nextDouble() < chance;
    }
}
