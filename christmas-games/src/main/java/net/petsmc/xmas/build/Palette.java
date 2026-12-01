package net.petsmc.xmas.build;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Leaves;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Named block data and colour lists for festive builds.
 * <p>{@link #of(String)} parses block state strings once and caches them; it is safe to call
 * from the async blueprint thread. Leaves are always made persistent.
 */
public final class Palette {

    private static final Map<String, BlockData> CACHE = new ConcurrentHashMap<>();

    private Palette() {
    }

    /**
     * Block data for a state string like {@code "spruce_leaves[persistent=true]"} or
     * {@code "minecraft:lantern[hanging=true]"} (namespace optional). Cached.
     */
    public static BlockData of(String state) {
        int br = state.indexOf('[');
        String head = br < 0 ? state : state.substring(0, br);
        String key = head.indexOf(':') >= 0 ? state : "minecraft:" + state;
        return CACHE.computeIfAbsent(key, k -> persistent(Bukkit.createBlockData(k)));
    }

    /** Default block data of a material (leaves made persistent). Cached. */
    public static BlockData of(Material m) {
        return CACHE.computeIfAbsent(m.getKey().toString(), k -> persistent(m.createBlockData()));
    }

    /** The first state string that parses (for blocks renamed between versions). */
    public static BlockData first(String... states) {
        IllegalArgumentException last = null;
        for (String s : states) {
            try {
                return of(s);
            } catch (IllegalArgumentException e) {
                last = e;
            }
        }
        throw last != null ? last : new IllegalArgumentException("no states");
    }

    /** Returns leaves as persistent=true (a copy), anything else unchanged. */
    public static BlockData persistent(BlockData data) {
        if (data instanceof Leaves l && !l.isPersistent()) {
            Leaves c = (Leaves) l.clone();
            c.setPersistent(true);
            return c;
        }
        return data;
    }

    /** Stairs state string helper: {@code stairs("spruce_stairs", Dir.NORTH, false)}. */
    public static BlockData stairs(String id, Dir facing, boolean upsideDown) {
        return of(id + "[facing=" + facing.id() + ",half=" + (upsideDown ? "top" : "bottom") + ",shape=straight]");
    }

    /** Snow layer with 1..8 layers. */
    public static BlockData snowLayer(int layers) {
        int l = Math.max(1, Math.min(8, layers));
        return of("snow[layers=" + l + "]");
    }

    /** A log/pillar on an axis: {@code log("spruce_log", 'x')}. */
    public static BlockData axis(String id, char axis) {
        return of(id + "[axis=" + axis + "]");
    }

    /** An iron chain along an axis ('x', 'y' or 'z'): thin wire / hanging string. */
    public static BlockData chain(char axis) {
        return first("iron_chain[axis=" + axis + "]", "chain[axis=" + axis + "]");
    }

    /** Invisible light source block (level 0-15): lights an area without showing anything. */
    public static BlockData light(int level) {
        return of("light[level=" + Math.max(0, Math.min(15, level)) + "]");
    }

    /** Pick from a list with a Random. */
    public static <T> T pick(List<T> list, Random r) {
        return list.get(r.nextInt(list.size()));
    }

    // ---------------------------------------------------------------- constants

    public static final BlockData AIR = of(Material.AIR);
    public static final BlockData SNOW_BLOCK = of(Material.SNOW_BLOCK);
    public static final BlockData SNOW = snowLayer(1);
    public static final BlockData PACKED_ICE = of(Material.PACKED_ICE);
    public static final BlockData BLUE_ICE = of(Material.BLUE_ICE);
    public static final BlockData ICE = of(Material.ICE);

    public static final BlockData SPRUCE_LEAVES = of("spruce_leaves[persistent=true]");
    public static final BlockData DARK_OAK_LEAVES = of("dark_oak_leaves[persistent=true]");
    public static final BlockData SPRUCE_LOG = axis("spruce_log", 'y');
    public static final BlockData SPRUCE_WOOD = of("spruce_wood[axis=y]");
    public static final BlockData STRIPPED_SPRUCE_LOG = axis("stripped_spruce_log", 'y');
    public static final BlockData SPRUCE_PLANKS = of(Material.SPRUCE_PLANKS);
    public static final BlockData DARK_OAK_PLANKS = of(Material.DARK_OAK_PLANKS);
    public static final BlockData SPRUCE_FENCE = of(Material.SPRUCE_FENCE);
    public static final BlockData DARK_OAK_FENCE = of(Material.DARK_OAK_FENCE);

    public static final BlockData RED = of(Material.RED_CONCRETE);
    public static final BlockData WHITE = of(Material.WHITE_CONCRETE);
    public static final BlockData GREEN = of(Material.GREEN_CONCRETE);
    public static final BlockData LIME = of(Material.LIME_CONCRETE);
    public static final BlockData BLACK = of(Material.BLACK_CONCRETE);
    public static final BlockData ORANGE = of(Material.ORANGE_CONCRETE);
    public static final BlockData GOLD = of(Material.GOLD_BLOCK);
    public static final BlockData QUARTZ = of(Material.QUARTZ_BLOCK);
    public static final BlockData RED_WOOL = of(Material.RED_WOOL);
    public static final BlockData WHITE_WOOL = of(Material.WHITE_WOOL);
    public static final BlockData BROWN_TERRACOTTA = of(Material.BROWN_TERRACOTTA);
    public static final BlockData WHITE_TERRACOTTA = of(Material.WHITE_TERRACOTTA);
    public static final BlockData BRICKS = of(Material.BRICKS);
    public static final BlockData STONE_BRICKS = of(Material.STONE_BRICKS);
    public static final BlockData COBBLESTONE = of(Material.COBBLESTONE);
    public static final BlockData COAL_BLOCK = of(Material.COAL_BLOCK);

    public static final BlockData GLOWSTONE = of(Material.GLOWSTONE);
    public static final BlockData SEA_LANTERN = of(Material.SEA_LANTERN);
    public static final BlockData SHROOMLIGHT = of(Material.SHROOMLIGHT);
    public static final BlockData OCHRE_FROGLIGHT = of("ochre_froglight[axis=y]");
    public static final BlockData VERDANT_FROGLIGHT = of("verdant_froglight[axis=y]");
    public static final BlockData PEARLESCENT_FROGLIGHT = of("pearlescent_froglight[axis=y]");
    /** Invisible light source, level 15. */
    public static final BlockData LIGHT = of("light[level=15]");
    public static final BlockData LANTERN = of("lantern[hanging=false]");
    public static final BlockData HANGING_LANTERN = of("lantern[hanging=true]");
    public static final BlockData CHAIN = first("iron_chain[axis=y]", "chain[axis=y]");
    public static final BlockData END_ROD_UP = of("end_rod[facing=up]");
    public static final BlockData CAMPFIRE = of("campfire[lit=true,signal_fire=false,facing=north]");
    public static final BlockData YELLOW_GLASS = of(Material.YELLOW_STAINED_GLASS);
    public static final BlockData GLASS = of(Material.GLASS);
    public static final BlockData CARVED_PUMPKIN = of(Material.CARVED_PUMPKIN);
    public static final BlockData WATER = of("water[level=0]");

    /** Light-emitting "bulbs" for string lights and garlands (yellow, green, pink, orange, warm, cool). */
    public static final List<BlockData> LIGHTS = List.of(
            OCHRE_FROGLIGHT, VERDANT_FROGLIGHT, PEARLESCENT_FROGLIGHT, SHROOMLIGHT, GLOWSTONE, SEA_LANTERN);

    /** Bauble colours for tree ornaments. */
    public static final List<BlockData> ORNAMENTS = List.of(
            RED, GOLD, of(Material.BLUE_CONCRETE), of(Material.IRON_BLOCK), WHITE,
            of(Material.PURPLE_CONCRETE), of(Material.RED_STAINED_GLASS), of(Material.LIGHT_BLUE_CONCRETE));

    /** Ornament-ball colours (materials). */
    public static final List<Material> BALL_COLOURS = List.of(
            Material.RED_CONCRETE, Material.LIGHT_BLUE_CONCRETE, Material.PURPLE_CONCRETE,
            Material.LIME_CONCRETE, Material.MAGENTA_CONCRETE, Material.BLUE_CONCRETE,
            Material.RED_STAINED_GLASS, Material.LIGHT_BLUE_STAINED_GLASS);

    /** Present box colours. */
    public static final List<Material> PRESENT_BOXES = List.of(
            Material.RED_CONCRETE, Material.GREEN_CONCRETE, Material.LIGHT_BLUE_CONCRETE,
            Material.PURPLE_CONCRETE, Material.WHITE_CONCRETE, Material.MAGENTA_CONCRETE,
            Material.BLUE_CONCRETE, Material.YELLOW_CONCRETE);

    /** Ribbon colours. */
    public static final List<Material> RIBBONS = List.of(
            Material.GOLD_BLOCK, Material.WHITE_WOOL, Material.RED_WOOL, Material.YELLOW_WOOL, Material.LIME_WOOL);

    /** A ribbon that contrasts with a box colour. */
    public static Material ribbonFor(Material box, Random r) {
        for (int i = 0; i < 8; i++) {
            Material m = pick(RIBBONS, r);
            String b = box.name(), rb = m.name();
            if (!b.startsWith(rb.substring(0, Math.min(3, rb.length())))) return m;
        }
        return Material.GOLD_BLOCK;
    }
}
