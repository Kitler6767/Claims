package me.claims;

import org.bukkit.Chunk;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class ClaimStore {
    private final ClaimsPlugin plugin;
    private final File file;
    final Map<String, Claim> claims = new HashMap<>();

    ClaimStore(ClaimsPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "claims.yml");
    }

    static String key(String world, int x, int z) {
        return world + ";" + x + ";" + z;
    }

    static String key(Chunk c) {
        return key(c.getWorld().getName(), c.getX(), c.getZ());
    }

    Claim get(Chunk c) {
        return claims.get(key(c));
    }

    boolean canAccess(Player p, Chunk c) {
        Claim claim = get(c);
        return claim == null || claim.allows(p.getUniqueId()) || p.hasPermission("claims.admin");
    }

    List<String> owned(UUID id) {
        List<String> result = new ArrayList<>();
        claims.forEach((k, v) -> { if (v.owner.equals(id)) result.add(k); });
        Collections.sort(result);
        return result;
    }

    void load() {
        YamlConfiguration yml = new YamlConfiguration();
        if (!file.exists()) return;
        try {
            yml.load(file);
            for (Map<?, ?> entry : yml.getMapList("claims")) {
                Claim claim = new Claim(UUID.fromString((String) entry.get("owner")));
                for (Object o : (List<?>) entry.get("trusted")) claim.trusted.add(UUID.fromString((String) o));
                claims.put((String) entry.get("chunk"), claim);
            }
        } catch (Exception e) {
            // Stop here so a damaged file is never overwritten with partial data
            throw new IllegalStateException("Could not read claims.yml", e);
        }
        loaded = true;
    }

    private boolean loaded;

    void save() {
        if (file.exists() && !loaded) return;
        List<Map<String, Object>> list = new ArrayList<>();
        claims.forEach((k, v) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("chunk", k);
            m.put("owner", v.owner.toString());
            m.put("trusted", v.trusted.stream().map(UUID::toString).toList());
            list.add(m);
        });
        YamlConfiguration yml = new YamlConfiguration();
        yml.set("claims", list);
        try {
            yml.save(file);
            loaded = true;
        } catch (IOException e) {
            plugin.getLogger().severe("Could not save claims.yml: " + e.getMessage());
        }
    }
}
