package pl.az.farm;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.util.math.BlockPos;

import java.nio.file.Files;
import java.nio.file.Path;

public class AzConfig {
    public int[] pos1;
    public int[] pos2;
    public int[] chest;
    /** co ile blokow sadzimy sadzonki (siatka od rogu obszaru) */
    public int spacing = 3;
    /** ile blokow w gore od rogow szukamy kłód */
    public int treeHeight = 14;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("az-drewno.json");
    }

    public static AzConfig load() {
        try {
            if (Files.exists(path())) {
                AzConfig c = GSON.fromJson(Files.readString(path()), AzConfig.class);
                if (c != null) return c;
            }
        } catch (Exception ignored) {
        }
        return new AzConfig();
    }

    public void save() {
        try {
            Files.writeString(path(), GSON.toJson(this));
        } catch (Exception ignored) {
        }
    }

    public static int[] arr(BlockPos p) {
        return new int[]{p.getX(), p.getY(), p.getZ()};
    }

    public BlockPos getChest() {
        return chest == null ? null : new BlockPos(chest[0], chest[1], chest[2]);
    }

    public boolean hasRegion() {
        return pos1 != null && pos2 != null;
    }

    public int minX() { return Math.min(pos1[0], pos2[0]); }
    public int maxX() { return Math.max(pos1[0], pos2[0]); }
    public int minZ() { return Math.min(pos1[2], pos2[2]); }
    public int maxZ() { return Math.max(pos1[2], pos2[2]); }
    /** poziom, na ktorym stoja sadzonki (stopy gracza w rogu) */
    public int minY() { return Math.min(pos1[1], pos2[1]); }
    public int maxY() { return Math.max(pos1[1], pos2[1]) + treeHeight; }

    public static String fmt(int[] a) {
        return a == null ? "§7nie ustawiono" : "§f" + a[0] + " " + a[1] + " " + a[2];
    }
}
