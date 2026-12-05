package net.petsmc.xmas.core;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.Collection;

/**
 * Small sound helpers for the important game moments. All vanilla sounds, on the Players slider
 * by default; the win tune is on Jukebox/Note Blocks and "spotted" on Master.
 */
public final class Sfx {

    private static Plugin plugin;

    private Sfx() {
    }

    static void init(Plugin p) {
        plugin = p;
    }

    /**
     * Plays a sound to one player at their position, on the Players slider (so game sounds can be
     * turned down without muting the whole server).
     */
    public static void play(Player p, Sound s, float volume, float pitch) {
        play(p, s, SoundCategory.PLAYERS, volume, pitch);
    }

    /** Plays a sound to one player at their position on a chosen sound slider. */
    public static void play(Player p, Sound s, SoundCategory cat, float volume, float pitch) {
        if (p != null && p.isOnline()) p.playSound(p.getLocation(), s, cat, volume, pitch);
    }

    /** Plays a sound to each player. */
    public static void play(Collection<? extends Player> ps, Sound s, float volume, float pitch) {
        for (Player p : ps) play(p, s, volume, pitch);
    }

    /** Plays a sound in the world at a location (everyone nearby hears it; Players slider). */
    public static void at(Location l, Sound s, float volume, float pitch) {
        at(l, s, SoundCategory.PLAYERS, volume, pitch);
    }

    /** Plays a sound in the world at a location on a chosen sound slider. */
    public static void at(Location l, Sound s, SoundCategory cat, float volume, float pitch) {
        if (l != null && l.getWorld() != null) l.getWorld().playSound(l, s, cat, volume, pitch);
    }

    /** Plays a PetsMC house sound on Java and a vanilla equivalent on Bedrock. */
    public static void playCustom(Player p, String javaId, Sound bedrockFallback, SoundCategory cat, float volume, float pitch) {
        if (p == null || !p.isOnline()) return;
        if (Bedrock.is(p) || javaId == null || javaId.isEmpty()) {
            p.playSound(p.getLocation(), bedrockFallback, cat, volume, pitch);
        } else {
            p.playSound(p.getLocation(), javaId, cat, volume, pitch);
        }
    }

    /** Menu window open (PetsMC house convention: block.chest.open on MASTER). */
    public static void open(Player p) {
        play(p, Sound.BLOCK_CHEST_OPEN, SoundCategory.MASTER, 0.45f, 1.0f);
    }

    /** Menu / button click (PetsMC house sound: sounds:ui_click on Java, ui.button.click on Bedrock). */
    public static void click(Player p) {
        playCustom(p, "sounds:ui_click", Sound.UI_BUTTON_CLICK, SoundCategory.MASTER, 0.45f, 1.15f);
    }

    /** Locked / Coming Soon click (PetsMC house sound: sounds:trash on Java, bass on Bedrock). */
    public static void locked(Player p) {
        playCustom(p, "sounds:trash", Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.MASTER, 0.35f, 1.0f);
    }

    /** Reward / Candy Canes gain (PetsMC house sound: sounds:money_gain on Java, xp orb on Bedrock). */
    public static void reward(Player p) {
        playCustom(p, "sounds:money_gain", Sound.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.MASTER, 0.5f, 1.2f);
    }

    /** A click on the Santa NPC: a soft two-bell jingle. */
    public static void santa(Player p) {
        play(p, Sound.BLOCK_NOTE_BLOCK_BELL, 0.35f, pitch(18));
        play(p, Sound.BLOCK_NOTE_BLOCK_CHIME, 0.3f, pitch(22));
    }

    /** Countdown tick (5-4-3-2-1); higher pitch as it gets closer. */
    public static void countdown(Player p, int secondsLeft) {
        play(p, Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1.0f + Math.max(0, 5 - secondsLeft) * 0.1f);
        play(p, Sound.BLOCK_NOTE_BLOCK_BELL, 0.5f, 0.8f + Math.max(0, 5 - secondsLeft) * 0.08f);
    }

    /** GO! */
    public static void go(Player p) {
        play(p, Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.6f);
        play(p, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 0.8f, 1.2f);
    }

    /** Joined a lobby / game. */
    public static void join(Player p) {
        play(p, Sound.BLOCK_NOTE_BLOCK_CHIME, 0.8f, 1.4f);
    }

    /** Eliminated / fell out. */
    public static void eliminated(Player p) {
        play(p, Sound.ENTITY_ITEM_BREAK, 1f, 0.7f);
        play(p, Sound.BLOCK_GLASS_BREAK, 0.7f, 0.8f);
    }

    /** Someone else was eliminated (quiet). */
    public static void otherEliminated(Player p) {
        play(p, Sound.BLOCK_NOTE_BLOCK_BASS, 0.5f, 0.8f);
    }

    /** Failed attempt (dropper "Splat!"). */
    public static void fail(Player p) {
        play(p, Sound.ENTITY_SLIME_SQUISH, 1f, 0.6f);
        play(p, Sound.ENTITY_PLAYER_HURT, 0.6f, 1f);
    }

    /** Level complete / delivered. */
    public static void success(Player p) {
        play(p, Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.4f);
        play(p, Sound.BLOCK_NOTE_BLOCK_CHIME, 0.8f, 1.8f);
    }

    /** Spotted by a watcher. */
    public static void spotted(Player p) {
        // Master on purpose: being caught must cut through whatever the player turned down
        play(p, Sound.ENTITY_VILLAGER_NO, SoundCategory.MASTER, 1f, 1.3f);
        play(p, Sound.BLOCK_BELL_USE, SoundCategory.MASTER, 0.8f, 0.7f);
    }

    /** Refused action (PetsMC house sound: sounds:trash on Java, bass on Bedrock). */
    public static void error(Player p) {
        playCustom(p, "sounds:trash", Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.MASTER, 0.5f, 0.7f);
    }

    /** Win fanfare + the first bar of "Jingle Bells" on bells. */
    public static void win(Player p) {
        play(p, Sound.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.RECORDS, 0.8f, 1f);
        jingle(p);
    }

    /** "Jingle bells, jingle bells, jingle all the way" (E E E, E E E, E G C D E) on note-block bells. */
    public static void jingle(Player p) {
        if (plugin == null || p == null) return;
        // pitch = 2^((semitone - 12) / 12) with F#3 = 0; E=10, G=13, C=6, D=8
        float e = pitch(10), g = pitch(13), c = pitch(6), d = pitch(8);
        float[] notes = {e, e, e, e, e, e, e, g, c, d, e};
        int[] at = {0, 4, 8, 16, 20, 24, 32, 36, 40, 46, 52};
        for (int i = 0; i < notes.length; i++) {
            float n = notes[i];
            // Jukebox/Note Blocks slider: the tune can be turned down on its own
            Bukkit.getScheduler().runTaskLater(plugin, () -> play(p, Sound.BLOCK_NOTE_BLOCK_BELL, SoundCategory.RECORDS, 0.9f, n), at[i]);
        }
    }

    private static float pitch(int semitone) {
        return (float) Math.pow(2.0, (semitone - 12) / 12.0);
    }
}
