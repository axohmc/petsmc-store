package net.petsmc.xmas.core;

import net.petsmc.xmas.XmasGames;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * /xmas (aliases christmas, xmasgames).
 * Everyone (xmas.play): menu, join &lt;id&gt;, leave, stats [player], top &lt;id&gt;.
 * Admin (xmas.admin): forcestart &lt;id&gt;, stop &lt;id&gt;, rebuild &lt;id|all&gt;, visit &lt;id&gt;, reload, bypass,
 * npc &lt;set|remove|tp&gt;.
 */
public final class XmasCommand implements TabExecutor {

    private static final List<String> PLAYER_SUBS = List.of("join", "leave", "stats", "top", "help");
    private static final List<String> ADMIN_SUBS = List.of("forcestart", "stop", "rebuild", "visit", "reload", "bypass", "npc");
    private static final List<String> NPC_SUBS = List.of("set", "remove", "tp");
    public static final String PERM_PLAY = "xmas.play";
    public static final String PERM_ADMIN = "xmas.admin";

    private final XmasGames plugin;

    public XmasCommand(XmasGames plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] args) {
        if (!s.hasPermission(PERM_PLAY)) {
            Msg.send(s, "general.no-permission");
            return true;
        }
        if (args.length == 0) {
            if (s instanceof Player p) plugin.menu().open(p);
            else help(s);
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (ADMIN_SUBS.contains(sub) && !s.hasPermission(PERM_ADMIN)) {
            Msg.send(s, "general.no-permission");
            return true;
        }
        switch (sub) {
            case "help" -> help(s);
            case "join" -> {
                Player p = player(s);
                if (p == null) return true;
                if (args.length < 2) {
                    Msg.send(s, "command.usage", "usage", Msg.escape("/" + label + " join <" + ids("|") + ">"));
                    return true;
                }
                plugin.games().join(p, args[1]);
            }
            case "leave" -> {
                Player p = player(s);
                if (p == null) return true;
                if (!plugin.games().leave(p, LeaveReason.COMMAND)) Msg.send(p, "general.not-in-game");
            }
            case "stats" -> stats(s, args);
            case "top" -> top(s, label, args);
            case "forcestart", "stop", "visit" -> {
                if (args.length < 2) {
                    Msg.send(s, "command.usage", "usage", Msg.escape("/" + label + " " + sub + " <" + ids("|") + ">"));
                    return true;
                }
                GameMode m = plugin.games().mode(args[1]);
                if (m == null) {
                    Msg.send(s, "general.unknown-game", "game", Msg.escape(args[1]));
                    return true;
                }
                if (!plugin.games().isEnabled(m)) {
                    Msg.send(s, "general.not-ready", "game", GameManager.gameName(m.id()));
                    return true;
                }
                switch (sub) {
                    case "forcestart" -> m.forceStart(s);
                    case "stop" -> m.stop(s);
                    default -> {
                        Player p = player(s);
                        if (p != null) plugin.games().visit(p, m);
                    }
                }
            }
            case "rebuild" -> {
                if (args.length < 2) {
                    Msg.send(s, "command.usage", "usage", Msg.escape("/" + label + " rebuild <" + ids("|") + "|all>"));
                    return true;
                }
                if (args[1].equalsIgnoreCase("all")) {
                    for (GameMode m : plugin.games().modes()) if (plugin.games().isEnabled(m)) m.rebuild(s);
                    return true;
                }
                GameMode m = plugin.games().mode(args[1]);
                if (m == null || !plugin.games().isEnabled(m)) {
                    Msg.send(s, "general.unknown-game", "game", Msg.escape(args[1]));
                    return true;
                }
                m.rebuild(s);
            }
            case "reload" -> {
                plugin.reloadAll();
                Msg.send(s, "command.reloaded");
            }
            case "bypass" -> {
                Player p = player(s);
                if (p == null) return true;
                boolean on = plugin.worldListener().toggleBypass(p);
                Msg.send(p, on ? "command.bypass-on" : "command.bypass-off");
            }
            case "npc" -> npc(s, label, args);
            default -> {
                GameMode m = plugin.games().mode(sub);
                if (m != null && args.length >= 2) {
                    if (!s.hasPermission(PERM_ADMIN)) {
                        Msg.send(s, "general.no-permission");
                        return true;
                    }
                    if (!plugin.games().isEnabled(m)) {
                        Msg.send(s, "general.not-ready", "game", GameManager.gameName(m.id()));
                        return true;
                    }
                    if (!m.adminSubcommand(s, label, args)) help(s);
                } else if (m != null && s instanceof Player p) {
                    plugin.games().join(p, m.id()); // /xmas tntrun
                } else {
                    help(s);
                }
            }
        }
        return true;
    }

    /** /xmas npc set|remove|tp: the Santa NPC that opens the games menu. */
    private void npc(CommandSender s, String label, String[] args) {
        String what = args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "";
        if (!NPC_SUBS.contains(what)) {
            Msg.send(s, "command.usage", "usage", Msg.escape("/" + label + " npc <" + String.join("|", NPC_SUBS) + ">"));
            return;
        }
        switch (what) {
            case "set" -> {
                Player p = player(s);
                if (p == null) return;
                if (plugin.games().isXmasWorld(p.getWorld())) {
                    Msg.send(p, "npc.game-world");
                    return;
                }
                if (!plugin.npc().set(p)) {
                    Msg.send(p, "npc.no-ground");
                    return;
                }
                Location l = plugin.npc().location();
                Msg.send(p, "npc.set", "world", Msg.escape(l.getWorld().getName()), "x", String.valueOf(l.getBlockX()),
                        "y", String.valueOf(l.getBlockY()), "z", String.valueOf(l.getBlockZ()));
            }
            case "remove" -> Msg.send(s, plugin.npc().remove() ? "npc.removed" : "npc.none");
            default -> {
                Player p = player(s);
                if (p == null) return;
                Location l = plugin.npc().location();
                if (l == null) {
                    String world = plugin.npc().spotWorld();
                    if (world == null) Msg.send(p, "npc.none");
                    else Msg.send(p, "npc.unloaded", "world", Msg.escape(world));
                    return;
                }
                // two blocks in front of Santa, looking at him
                Location to = l.clone().add(l.getDirection().setY(0).normalize().multiply(2));
                to.setYaw(l.getYaw() + 180f);
                to.setPitch(10f);
                p.teleport(to);
                Msg.send(p, "npc.tp");
            }
        }
    }

    private Player player(CommandSender s) {
        if (s instanceof Player p) return p;
        Msg.send(s, "general.players-only");
        return null;
    }

    private String ids(String sep) {
        List<String> out = new ArrayList<>();
        for (GameMode m : plugin.games().modes()) out.add(m.id());
        return String.join(sep, out);
    }

    private void help(CommandSender s) {
        Msg.sendRaw(s, "command.help-header");
        for (String line : Msg.rawLines("command.help")) s.sendMessage(Msg.parse(line, "ids", ids(" | ")));
        if (s.hasPermission(PERM_ADMIN)) {
            for (String line : Msg.rawLines("command.help-admin")) s.sendMessage(Msg.parse(line, "ids", ids(" | ")));
        }
    }

    private void stats(CommandSender s, String[] args) {
        UUID u;
        String name;
        if (args.length >= 2) {
            Player online = Bukkit.getPlayerExact(args[1]);
            if (online != null) {
                u = online.getUniqueId();
                name = online.getName();
            } else {
                u = plugin.stats().findByName(args[1]);
                name = u == null ? args[1] : plugin.stats().nameOf(u);
            }
            if (u == null) {
                Msg.send(s, "stats.unknown-player", "player", Msg.escape(args[1]));
                return;
            }
        } else if (s instanceof Player p) {
            u = p.getUniqueId();
            name = p.getName();
        } else {
            Msg.send(s, "general.players-only");
            return;
        }
        Msg.sendRaw(s, "stats.header", "player", name);
        for (GameMode m : plugin.games().modes()) {
            long plays = plugin.stats().get(u, m.id(), Stats.PLAYS);
            long wins = plugin.stats().get(u, m.id(), Stats.WINS);
            boolean timed = Stats.isTimeField(m.topStat());
            long best = timed ? plugin.stats().best(u, m.id(), m.topStat()) : -1;
            String key = timed ? "stats.line-best" : "stats.line-wins";
            Msg.sendRaw(s, key, "game", GameManager.gameName(m.id()), "plays", Msg.num(plays), "wins", Msg.num(wins),
                    "best", best < 0 ? Msg.raw("stats.none") : Msg.timeExact(best));
        }
    }

    private List<String> allowedTopFields(GameMode m) {
        List<String> fields = new ArrayList<>();
        fields.add(Stats.WINS);
        fields.add(Stats.PLAYS);
        if (!fields.contains(m.topStat())) fields.add(m.topStat());
        if (!fields.contains(Stats.BEST_MS)) fields.add(Stats.BEST_MS);
        for (String extra : m.extraTopFields()) {
            if (!fields.contains(extra)) fields.add(extra);
        }
        return fields;
    }

    private void top(CommandSender s, String label, String[] args) {
        if (args.length < 2) {
            Msg.send(s, "command.usage", "usage", Msg.escape("/" + label + " top <" + ids("|") + ">"));
            return;
        }
        GameMode m = plugin.games().mode(args[1]);
        if (m == null) {
            Msg.send(s, "general.unknown-game", "game", Msg.escape(args[1]));
            return;
        }
        String field = m.topStat();
        if (args.length >= 3) {
            String req = args[2].toLowerCase(Locale.ROOT);
            if (allowedTopFields(m).contains(req)) field = req;
        }
        List<Stats.Entry> top = plugin.stats().top(m.id(), field, 10);
        String customName = m.topFieldName(field);
        String fieldName = customName != null ? customName
                : Msg.has("top.fields." + field) ? Msg.raw("top.fields." + field)
                : Stats.isTimeField(field) && Msg.has("top.fields." + Stats.BEST_MS) ? Msg.raw("top.fields." + Stats.BEST_MS)
                : field;
        Msg.sendRaw(s, "top.header", "game", GameManager.gameName(m.id()), "field", fieldName);
        if (top.isEmpty()) {
            Msg.sendRaw(s, "top.empty");
            return;
        }
        int rank = 1;
        boolean timed = Stats.isTimeField(field);
        for (Stats.Entry e : top) {
            String v = timed ? Msg.timeExact(e.value()) : Msg.num(e.value());
            Msg.sendRaw(s, "top.line", "rank", String.valueOf(rank++), "player", e.name(), "value", v);
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] args) {
        List<String> out = new ArrayList<>();
        if (!s.hasPermission(PERM_PLAY)) return out;
        if (args.length == 1) {
            out.addAll(PLAYER_SUBS);
            plugin.games().modes().stream().filter(plugin.games()::isEnabled).forEach(m -> out.add(m.id())); // /xmas tntrun
            if (s.hasPermission(PERM_ADMIN)) out.addAll(ADMIN_SUBS);
        } else if (args.length == 2) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            switch (sub) {
                case "join" -> plugin.games().modes().stream().filter(plugin.games()::isEnabled).forEach(m -> out.add(m.id()));
                case "top" -> plugin.games().modes().forEach(m -> out.add(m.id()));
                case "forcestart", "stop", "visit" -> {
                    if (s.hasPermission(PERM_ADMIN)) {
                        plugin.games().modes().stream().filter(plugin.games()::isEnabled).forEach(m -> out.add(m.id()));
                    }
                }
                case "rebuild" -> {
                    if (s.hasPermission(PERM_ADMIN)) {
                        plugin.games().modes().forEach(m -> out.add(m.id()));
                        out.add("all");
                    }
                }
                case "npc" -> {
                    if (s.hasPermission(PERM_ADMIN)) out.addAll(NPC_SUBS);
                }
                case "stats" -> Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
                default -> {
                    if (s.hasPermission(PERM_ADMIN)) {
                        GameMode m = plugin.games().mode(sub);
                        if (m != null && plugin.games().isEnabled(m)) out.addAll(m.adminTabComplete(s, args));
                    }
                }
            }
        } else if (args.length == 3 && args[0].equalsIgnoreCase("top")) {
            GameMode m = plugin.games().mode(args[1]);
            if (m != null) out.addAll(allowedTopFields(m));
            else out.addAll(List.of(Stats.WINS, Stats.PLAYS, Stats.BEST_MS));
        } else if (args.length >= 3 && s.hasPermission(PERM_ADMIN)) {
            GameMode m = plugin.games().mode(args[0].toLowerCase(Locale.ROOT));
            if (m != null && plugin.games().isEnabled(m)) out.addAll(m.adminTabComplete(s, args));
        }
        String last = args[args.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(o -> !o.toLowerCase(Locale.ROOT).startsWith(last));
        return out;
    }
}
