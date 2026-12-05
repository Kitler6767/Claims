package me.claims;

import org.bukkit.ChatColor;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.hanging.*;
import org.bukkit.event.player.*;
import org.bukkit.projectiles.ProjectileSource;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

public class ProtectionListener implements Listener {
    private final ClaimStore store;

    ProtectionListener(ClaimStore store) {
        this.store = store;
    }

    private void guard(Player p, Block b, Cancellable e) {
        if (!store.canAccess(p, b.getChunk())) {
            e.setCancelled(true);
            p.sendMessage(ChatColor.RED + "This land is claimed.");
        }
    }

    private UUID owner(Block b) {
        Claim c = store.get(b.getChunk());
        return c == null ? null : c.owner;
    }

    /** True if something from 'from' would reach into someone else's claim. */
    private boolean intrudes(Block from, Block to) {
        UUID target = owner(to);
        return target != null && !Objects.equals(owner(from), target);
    }

    private static Player source(Entity e) {
        if (e instanceof Player p) return p;
        if (e instanceof Projectile pr) {
            ProjectileSource s = pr.getShooter();
            if (s instanceof Player p) return p;
        }
        if (e instanceof TNTPrimed t && t.getSource() instanceof Player p) return p;
        return null;
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) { guard(e.getPlayer(), e.getBlock(), e); }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) { guard(e.getPlayer(), e.getBlock(), e); }

    @EventHandler(ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent e) { guard(e.getPlayer(), e.getBlock(), e); }

    @EventHandler(ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent e) { guard(e.getPlayer(), e.getBlock(), e); }

    // Not ignoreCancelled: air clicks arrive pre-cancelled
    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (e.getClickedBlock() != null) guard(e.getPlayer(), e.getClickedBlock(), e);
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        if (!(e.getRightClicked() instanceof Player)) guard(e.getPlayer(), e.getRightClicked().getLocation().getBlock(), e);
    }

    @EventHandler(ignoreCancelled = true)
    public void onArmorStand(PlayerArmorStandManipulateEvent e) {
        guard(e.getPlayer(), e.getRightClicked().getLocation().getBlock(), e);
    }

    /** Protects animals, villagers, armor stands etc. Monsters stay attackable. */
    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        if (e.getEntity() instanceof Player || e.getEntity() instanceof Monster) return;
        Player p = source(e.getDamager());
        if (p != null) guard(p, e.getEntity().getLocation().getBlock(), e);
    }

    @EventHandler(ignoreCancelled = true)
    public void onHangingBreak(HangingBreakByEntityEvent e) {
        Player p = source(e.getRemover());
        if (p != null) guard(p, e.getEntity().getLocation().getBlock(), e);
        else if (store.get(e.getEntity().getLocation().getChunk()) != null) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onHangingPlace(HangingPlaceEvent e) {
        if (e.getPlayer() != null) guard(e.getPlayer(), e.getEntity().getLocation().getBlock(), e);
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) {
        e.blockList().removeIf(b -> store.get(b.getChunk()) != null);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        e.blockList().removeIf(b -> store.get(b.getChunk()) != null);
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityChange(EntityChangeBlockEvent e) {
        if ((e.getEntity() instanceof Enderman || e.getEntity() instanceof Wither)
                && store.get(e.getBlock().getChunk()) != null) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBurn(BlockBurnEvent e) {
        if (store.get(e.getBlock().getChunk()) != null) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent e) {
        if (e.getPlayer() != null) guard(e.getPlayer(), e.getBlock(), e);
        else if (store.get(e.getBlock().getChunk()) != null) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFlow(BlockFromToEvent e) {
        if (intrudes(e.getBlock(), e.getToBlock())) e.setCancelled(true);
    }

    private boolean pistonIntrudes(Block piston, List<Block> moved, BlockFace dir) {
        if (intrudes(piston, piston.getRelative(dir))) return true;
        for (Block b : moved) {
            if (intrudes(piston, b) || intrudes(piston, b.getRelative(dir))) return true;
        }
        return false;
    }

    @EventHandler(ignoreCancelled = true)
    public void onExtend(BlockPistonExtendEvent e) {
        if (pistonIntrudes(e.getBlock(), e.getBlocks(), e.getDirection())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onRetract(BlockPistonRetractEvent e) {
        for (Block b : e.getBlocks()) {
            if (intrudes(e.getBlock(), b)) { e.setCancelled(true); return; }
        }
    }
}
