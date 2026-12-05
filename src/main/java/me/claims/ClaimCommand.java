package me.claims;

import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;

public class ClaimCommand implements TabExecutor, Listener {
    private static class Menu implements InventoryHolder {
        Inventory inventory;
        int x, z;
        String world;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final ClaimsPlugin plugin;
    private final ClaimStore store;

    ClaimCommand(ClaimsPlugin plugin, ClaimStore store) {
        this.plugin = plugin;
        this.store = store;
    }

    private static void msg(Player p, String text) {
        p.sendMessage(ChatColor.GOLD + "[Claims] " + ChatColor.YELLOW + text);
    }

    private static String name(UUID id) {
        String n = Bukkit.getOfflinePlayer(id).getName();
        return n == null ? id.toString() : n;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Players only.");
            return true;
        }
        String sub = args.length == 0 ? "menu" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "menu" -> openMenu(p);
            case "claim" -> claim(p, p.getLocation().getChunk());
            case "unclaim" -> unclaim(p, p.getLocation().getChunk());
            case "trust", "untrust" -> trust(p, args, sub.equals("trust"));
            case "info" -> info(p);
            case "list" -> {
                List<String> mine = store.owned(p.getUniqueId());
                msg(p, "You have " + mine.size() + "/" + plugin.getConfig().getInt("max-claims") + " claims.");
                for (String k : mine) {
                    String[] s = k.split(";");
                    msg(p, s[0] + " at x=" + (Integer.parseInt(s[1]) * 16 + 8) + " z=" + (Integer.parseInt(s[2]) * 16 + 8));
                }
            }
            default -> msg(p, "/claims (map menu), claim, unclaim, trust <player>, untrust <player>, info, list");
        }
        return true;
    }

    private void claim(Player p, Chunk c) {
        if (plugin.getConfig().getStringList("disabled-worlds").contains(c.getWorld().getName())) {
            msg(p, "You can't claim in this world.");
        } else if (store.get(c) != null) {
            msg(p, "That chunk is already claimed.");
        } else if (!p.hasPermission("claims.admin")
                && store.owned(p.getUniqueId()).size() >= plugin.getConfig().getInt("max-claims")) {
            msg(p, "You've reached your claim limit.");
        } else {
            Claim claim = new Claim(p.getUniqueId());
            store.claims.put(ClaimStore.key(c), claim);
            store.save();
            msg(p, "Chunk claimed!");
        }
    }

    private void unclaim(Player p, Chunk c) {
        Claim claim = store.get(c);
        if (claim == null) {
            msg(p, "This chunk isn't claimed.");
        } else if (!claim.owner.equals(p.getUniqueId()) && !p.hasPermission("claims.admin")) {
            msg(p, "That isn't your claim.");
        } else {
            store.claims.remove(ClaimStore.key(c));
            store.save();
            msg(p, "Chunk unclaimed.");
        }
    }

    /** Trust applies to every claim the player owns. */
    private void trust(Player p, String[] args, boolean add) {
        if (args.length < 2) {
            msg(p, "Usage: /claims " + args[0] + " <player>");
            return;
        }
        Player online = Bukkit.getPlayerExact(args[1]);
        @SuppressWarnings("deprecation")
        OfflinePlayer target = online != null ? online : Bukkit.getOfflinePlayer(args[1]);
        if (online == null && !target.hasPlayedBefore()) {
            msg(p, "That player has never joined.");
            return;
        }
        List<String> mine = store.owned(p.getUniqueId());
        if (mine.isEmpty()) {
            msg(p, "Claim a chunk first.");
            return;
        }
        for (String k : mine) {
            if (add) store.claims.get(k).trusted.add(target.getUniqueId());
            else store.claims.get(k).trusted.remove(target.getUniqueId());
        }
        store.save();
        msg(p, (add ? "Trusted " : "Untrusted ") + args[1] + " on all your current claims.");
    }

    private void info(Player p) {
        Claim claim = store.get(p.getLocation().getChunk());
        if (claim == null) {
            msg(p, "Wilderness.");
            return;
        }
        msg(p, "Owner: " + name(claim.owner));
        msg(p, "Trusted: " + String.join(", ", claim.trusted.stream().map(ClaimCommand::name).toList()));
    }

    private void openMenu(Player p) {
        Chunk center = p.getLocation().getChunk();
        Menu menu = new Menu();
        menu.world = center.getWorld().getName();
        menu.x = center.getX();
        menu.z = center.getZ();
        menu.inventory = Bukkit.createInventory(menu, 45, "Claim Map (north is up)");
        draw(p, menu);
        p.openInventory(menu.inventory);
    }

    private void draw(Player p, Menu menu) {
        for (int slot = 0; slot < 45; slot++) {
            int x = menu.x + slot % 9 - 4;
            int z = menu.z + slot / 9 - 2;
            Claim claim = store.claims.get(ClaimStore.key(menu.world, x, z));
            Material icon;
            String title;
            if (claim == null) {
                icon = Material.LIGHT_GRAY_STAINED_GLASS_PANE;
                title = ChatColor.GRAY + "Wilderness (click to claim)";
            } else if (claim.owner.equals(p.getUniqueId())) {
                icon = Material.LIME_STAINED_GLASS_PANE;
                title = ChatColor.GREEN + "Your claim (click to unclaim)";
            } else if (claim.allows(p.getUniqueId())) {
                icon = Material.LIGHT_BLUE_STAINED_GLASS_PANE;
                title = ChatColor.AQUA + "Trusted: " + name(claim.owner);
            } else {
                icon = Material.RED_STAINED_GLASS_PANE;
                title = ChatColor.RED + "Claimed by " + name(claim.owner);
            }
            ItemStack item = new ItemStack(icon);
            ItemMeta meta = item.getItemMeta();
            meta.setDisplayName(title);
            List<String> lore = new ArrayList<>();
            lore.add(ChatColor.DARK_GRAY + "Chunk " + x + ", " + z);
            if (slot == 22) lore.add(ChatColor.WHITE + "You are here");
            meta.setLore(lore);
            item.setItemMeta(meta);
            menu.inventory.setItem(slot, item);
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Menu menu)) return;
        e.setCancelled(true);
        int slot = e.getRawSlot();
        if (!(e.getWhoClicked() instanceof Player p) || slot < 0 || slot >= 45) return;
        World world = Bukkit.getWorld(menu.world);
        if (world == null) return;
        Chunk c = world.getChunkAt(menu.x + slot % 9 - 4, menu.z + slot / 9 - 2);
        Claim claim = store.get(c);
        if (claim == null) claim(p, c);
        else if (claim.owner.equals(p.getUniqueId())) unclaim(p, c);
        draw(p, menu);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Menu) e.setCancelled(true);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            return List.of("menu", "claim", "unclaim", "trust", "untrust", "info", "list", "help").stream()
                    .filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        }
        return null; // player names
    }
}
