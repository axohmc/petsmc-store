package net.petsmc.xmas.games.dropper;

import net.petsmc.xmas.build.Blueprint;
import net.petsmc.xmas.build.Palette;
import org.bukkit.block.data.BlockData;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;

/**
 * Pure off-thread loader for compact gzipped {@code .xdrop} Christmas dropper shaft resources
 * ({@code /dropper/<key>.xdrop}). Places blocks directly into a {@link Blueprint} with zero Bukkit
 * World access, and returns the exact parsed metadata for fairness verification.
 */
final class DropperXdrop {

    record ShaftMeta(int width, int height, int depth, int spawnLx, int spawnLy, int spawnLz, int poolLy, int placedBlocks) {
    }

    private DropperXdrop() {
    }

    static ShaftMeta loadInto(Blueprint bp, String key, int originX, int originY, int originZ) {
        String path = "/dropper/" + key + ".xdrop";
        try (InputStream raw = DropperXdrop.class.getResourceAsStream(path)) {
            if (raw == null) throw new IllegalStateException("Missing dropper resource: " + path);
            try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(raw)))) {
                byte[] magic = new byte[4];
                in.readFully(magic);
                if (magic[0] != 'X' || magic[1] != 'D' || magic[2] != 'R' || magic[3] != 'P') {
                    throw new IllegalStateException("Bad .xdrop header in " + path);
                }
                int ver = in.readUnsignedByte();
                if (ver != 1) throw new IllegalStateException("Unsupported .xdrop version " + ver + " in " + path);
                int w = in.readUnsignedShort();
                int h = in.readUnsignedShort();
                int d = in.readUnsignedShort();
                int spawnLx = in.readUnsignedShort();
                int spawnLy = in.readUnsignedShort();
                int spawnLz = in.readUnsignedShort();
                int poolLy = in.readUnsignedShort();
                int palLen = in.readUnsignedShort();

                BlockData[] pal = new BlockData[palLen];
                for (int i = 0; i < palLen; i++) {
                    int slen = in.readUnsignedShort();
                    byte[] sb = new byte[slen];
                    in.readFully(sb);
                    String state = new String(sb, StandardCharsets.UTF_8);
                    pal[i] = "air".equals(state) ? null : Palette.of(state);
                }

                int runs = in.readInt();
                int idx = 0;
                int placed = 0;
                int hd = h * d;
                for (int r = 0; r < runs; r++) {
                    int runLen = in.readUnsignedShort();
                    int palIdx = in.readUnsignedShort();
                    BlockData bd = (palIdx > 0 && palIdx < palLen) ? pal[palIdx] : null;
                    if (bd == null) {
                        idx += runLen;
                        continue;
                    }
                    for (int k = 0; k < runLen; k++) {
                        int lx = idx / hd;
                        int rem = idx - lx * hd;
                        int ly = rem / d;
                        int lz = rem - ly * d;
                        bp.set(originX + lx, originY + ly, originZ + lz, bd);
                        idx++;
                        placed++;
                    }
                }
                return new ShaftMeta(w, h, d, spawnLx, spawnLy, spawnLz, poolLy, placed);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Failed loading dropper map " + path, e);
        }
    }
}
