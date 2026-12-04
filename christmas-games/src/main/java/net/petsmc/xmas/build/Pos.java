package net.petsmc.xmas.build;

/** An immutable block position used by the build helpers. */
public record Pos(int x, int y, int z) {

    public static Pos of(int x, int y, int z) {
        return new Pos(x, y, z);
    }

    public Pos add(int dx, int dy, int dz) {
        return new Pos(x + dx, y + dy, z + dz);
    }

    public double distance(Pos o) {
        double ax = x - o.x, ay = y - o.y, az = z - o.z;
        return Math.sqrt(ax * ax + ay * ay + az * az);
    }
}
