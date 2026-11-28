package de.orbital;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public final class OrbitalPlugin extends JavaPlugin implements Listener {

    private NamespacedKey keyType;
    private NamespacedKey keyDelay;

    enum StrikeType {
        NUKE("Nuke", Material.TNT, NamedTextColor.RED),
        STAB("Stab", Material.NETHERITE_SWORD, NamedTextColor.AQUA),
        PEARL("Pearl Rod", Material.ENDER_PEARL, NamedTextColor.DARK_PURPLE);

        final String label;
        final Material icon;
        final NamedTextColor color;

        StrikeType(String label, Material icon, NamedTextColor color) {
            this.label = label;
            this.icon = icon;
            this.color = color;
        }
    }

    /** Hält die Auswahl des Spielers im Menü. */
    static final class MenuHolder implements InventoryHolder {
        StrikeType type = StrikeType.NUKE;
        int amount = 1;
        int delay = 5;
        Inventory inv;

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    // Menü-Slots
    private static final int SLOT_NUKE = 11;
    private static final int SLOT_STAB = 13;
    private static final int SLOT_PEARL = 15;
    private static final int SLOT_AMOUNT_MINUS = 19;
    private static final int SLOT_AMOUNT_SHOW = 20;
    private static final int SLOT_AMOUNT_PLUS = 21;
    private static final int SLOT_DELAY_MINUS = 23;
    private static final int SLOT_DELAY_SHOW = 24;
    private static final int SLOT_DELAY_PLUS = 25;
    private static final int SLOT_CONFIRM = 31;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        keyType = new NamespacedKey(this, "orbital_type");
        keyDelay = new NamespacedKey(this, "orbital_delay");
        Bukkit.getPluginManager().registerEvents(this, this);
        getLogger().info("OrbitalRod aktiviert.");
    }

    // ------------------------------------------------------------------ Command

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Nur Spieler können diesen Befehl nutzen.");
            return true;
        }
        if (!p.hasPermission("orbital.use")) {
            p.sendMessage(Component.text("Dafür hast du keine Rechte.", NamedTextColor.RED));
            return true;
        }
        openMenu(p);
        return true;
    }

    // ------------------------------------------------------------------ Menü

    private void openMenu(Player p) {
        MenuHolder h = new MenuHolder();
        h.inv = Bukkit.createInventory(h, 36, Component.text("Orbital Strike Rods", NamedTextColor.DARK_GRAY));
        render(h);
        p.openInventory(h.inv);
    }

    private void render(MenuHolder h) {
        Inventory inv = h.inv;
        ItemStack filler = item(Material.GRAY_STAINED_GLASS_PANE, Component.text(" "), false);
        for (int i = 0; i < inv.getSize(); i++) inv.setItem(i, filler);

        inv.setItem(SLOT_NUKE, typeItem(StrikeType.NUKE, h.type,
                "Riesige Explosion + herumfliegendes TNT."));
        inv.setItem(SLOT_STAB, typeItem(StrikeType.STAB, h.type,
                "Schmaler Schacht bis ganz nach unten."));
        inv.setItem(SLOT_PEARL, typeItem(StrikeType.PEARL, h.type,
                "Teleportiert dich zum Zielpunkt."));

        inv.setItem(SLOT_AMOUNT_MINUS, item(Material.RED_STAINED_GLASS_PANE,
                Component.text("-1 (Shift: -5)", NamedTextColor.RED), false));
        inv.setItem(SLOT_AMOUNT_SHOW, item(Material.FISHING_ROD,
                Component.text("Anzahl Rods: " + h.amount, NamedTextColor.YELLOW), false));
        inv.setItem(SLOT_AMOUNT_PLUS, item(Material.LIME_STAINED_GLASS_PANE,
                Component.text("+1 (Shift: +5)", NamedTextColor.GREEN), false));

        inv.setItem(SLOT_DELAY_MINUS, item(Material.RED_STAINED_GLASS_PANE,
                Component.text("-1s (Shift: -10s)", NamedTextColor.RED), false));
        inv.setItem(SLOT_DELAY_SHOW, item(Material.CLOCK,
                Component.text("Verzögerung: " + h.delay + "s", NamedTextColor.YELLOW), false,
                "Zeit zwischen Brechen der Rod", "und dem Einschlag."));
        inv.setItem(SLOT_DELAY_PLUS, item(Material.LIME_STAINED_GLASS_PANE,
                Component.text("+1s (Shift: +10s)", NamedTextColor.GREEN), false));

        inv.setItem(SLOT_CONFIRM, item(Material.EMERALD_BLOCK,
                Component.text("Rods erhalten", NamedTextColor.GREEN, TextDecoration.BOLD), false,
                h.amount + "x " + h.type.label + " (" + h.delay + "s)"));
    }

    private ItemStack typeItem(StrikeType t, StrikeType selected, String desc) {
        return item(t.icon, Component.text(t.label, t.color, TextDecoration.BOLD), t == selected, desc,
                t == selected ? "» Ausgewählt" : "Klicken zum Auswählen");
    }

    private ItemStack item(Material m, Component name, boolean glow, String... lore) {
        ItemStack it = new ItemStack(m);
        it.editMeta(meta -> {
            meta.displayName(name.decoration(TextDecoration.ITALIC, false));
            if (lore.length > 0) {
                List<Component> l = new ArrayList<>();
                for (String s : lore) {
                    l.add(Component.text(s, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
                }
                meta.lore(l);
            }
            if (glow) meta.setEnchantmentGlintOverride(true);
        });
        return it;
    }

    @EventHandler
    public void onMenuClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof MenuHolder h)) return;
        e.setCancelled(true);
        if (e.getClickedInventory() != e.getInventory()) return;
        if (!(e.getWhoClicked() instanceof Player p)) return;

        int maxAmount = getConfig().getInt("max-amount", 36);
        int maxDelay = getConfig().getInt("max-delay-seconds", 120);
        boolean shift = e.isShiftClick();

        switch (e.getSlot()) {
            case SLOT_NUKE -> h.type = StrikeType.NUKE;
            case SLOT_STAB -> h.type = StrikeType.STAB;
            case SLOT_PEARL -> h.type = StrikeType.PEARL;
            case SLOT_AMOUNT_MINUS -> h.amount = Math.max(1, h.amount - (shift ? 5 : 1));
            case SLOT_AMOUNT_PLUS -> h.amount = Math.min(maxAmount, h.amount + (shift ? 5 : 1));
            case SLOT_DELAY_MINUS -> h.delay = Math.max(0, h.delay - (shift ? 10 : 1));
            case SLOT_DELAY_PLUS -> h.delay = Math.min(maxDelay, h.delay + (shift ? 10 : 1));
            case SLOT_CONFIRM -> {
                p.closeInventory();
                giveRods(p, h.type, h.amount, h.delay);
                return;
            }
            default -> {
                return;
            }
        }
        render(h);
    }

    @EventHandler
    public void onMenuDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof MenuHolder) e.setCancelled(true);
    }

    // ------------------------------------------------------------------ Rod

    private void giveRods(Player p, StrikeType type, int amount, int delay) {
        for (int i = 0; i < amount; i++) {
            ItemStack rod = createRod(type, delay);
            p.getInventory().addItem(rod).values()
                    .forEach(left -> p.getWorld().dropItemNaturally(p.getLocation(), left));
        }
        p.sendMessage(Component.text("Du hast " + amount + "x " + type.label
                + " (Verzögerung " + delay + "s) erhalten.", NamedTextColor.GREEN));
    }

    private ItemStack createRod(StrikeType type, int delay) {
        ItemStack rod = new ItemStack(Material.FISHING_ROD);
        int max = Material.FISHING_ROD.getMaxDurability();
        rod.editMeta(meta -> {
            meta.displayName(Component.text("Orbital Strike Rod: " + type.label, type.color, TextDecoration.BOLD)
                    .decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(
                    Component.text("Werfen und wieder einholen,", NamedTextColor.GRAY)
                            .decoration(TextDecoration.ITALIC, false),
                    Component.text("dann bricht die Rod und der", NamedTextColor.GRAY)
                            .decoration(TextDecoration.ITALIC, false),
                    Component.text("Strike trifft dein Ziel.", NamedTextColor.GRAY)
                            .decoration(TextDecoration.ITALIC, false),
                    Component.text("Verzögerung: " + delay + "s", NamedTextColor.YELLOW)
                            .decoration(TextDecoration.ITALIC, false)));
            meta.setEnchantmentGlintOverride(true);
            ((Damageable) meta).setDamage(max - 1); // nur noch 1 Haltbarkeit
            PersistentDataContainer pdc = meta.getPersistentDataContainer();
            pdc.set(keyType, PersistentDataType.STRING, type.name());
            pdc.set(keyDelay, PersistentDataType.INTEGER, delay);
        });
        return rod;
    }

    @EventHandler(ignoreCancelled = true)
    public void onFish(PlayerFishEvent e) {
        // Nur beim Einholen reagieren, nicht beim Auswerfen
        switch (e.getState()) {
            case REEL_IN, IN_GROUND, CAUGHT_ENTITY, CAUGHT_FISH -> { }
            default -> { return; }
        }

        Player p = e.getPlayer();
        EquipmentSlot hand = e.getHand();
        if (hand == null) return;

        ItemStack rod = p.getInventory().getItem(hand);
        if (rod.getType() != Material.FISHING_ROD || !rod.hasItemMeta()) return;

        PersistentDataContainer pdc = rod.getItemMeta().getPersistentDataContainer();
        String typeName = pdc.get(keyType, PersistentDataType.STRING);
        Integer delay = pdc.get(keyDelay, PersistentDataType.INTEGER);
        if (typeName == null || delay == null) return;

        StrikeType type;
        try {
            type = StrikeType.valueOf(typeName);
        } catch (IllegalArgumentException ex) {
            return;
        }

        e.setCancelled(true); // kein normaler Fang

        double range = getConfig().getDouble("max-range", 250);
        RayTraceResult ray = p.rayTraceBlocks(range, FluidCollisionMode.NEVER);
        if (ray == null || ray.getHitPosition() == null) {
            p.sendActionBar(Component.text("Kein Ziel in Reichweite - die Rod bleibt heil.", NamedTextColor.RED));
            return;
        }

        World w = p.getWorld();
        Location target = ray.getHitPosition().toLocation(w);

        // Zielpunkt für die Pearl: freier Block vor der getroffenen Fläche
        Location pearlDest;
        Block hit = ray.getHitBlock();
        BlockFace face = ray.getHitBlockFace();
        if (hit != null && face != null) {
            pearlDest = hit.getRelative(face).getLocation().add(0.5, 0, 0.5);
        } else {
            pearlDest = target.clone();
        }

        // Rod "bricht"
        e.getHook().remove();
        p.getInventory().setItem(hand, null);
        w.playSound(p.getLocation(), Sound.ENTITY_ITEM_BREAK, 1f, 1f);
        w.spawnParticle(Particle.CRIT, p.getLocation().add(0, 1, 0), 20, 0.3, 0.3, 0.3, 0.1);
        p.sendMessage(Component.text("Die Rod ist zerbrochen! " + type.label + " in "
                + delay + "s.", type.color));

        startStrike(p, type, target, pearlDest, delay);
    }

    // ------------------------------------------------------------------ Strike

    private void startStrike(Player owner, StrikeType type, Location target, Location pearlDest, int delaySec) {
        if (delaySec <= 0) {
            execute(owner, type, target, pearlDest);
            return;
        }
        World w = target.getWorld();
        double ringRadius = type == StrikeType.NUKE ? 10 : 2;

        new BukkitRunnable() {
            int ticks = delaySec * 20;

            @Override
            public void run() {
                if (ticks <= 0) {
                    cancel();
                    execute(owner, type, target, pearlDest);
                    return;
                }
                // Lichtstrahl vom Himmel
                if (ticks % 2 == 0) {
                    for (int y = 0; y <= 60; y += 2) {
                        w.spawnParticle(Particle.END_ROD, target.getX(), target.getY() + y, target.getZ(),
                                1, 0.05, 0, 0.05, 0);
                    }
                    for (int i = 0; i < 24; i++) {
                        double a = (Math.PI * 2 / 24) * i;
                        w.spawnParticle(Particle.FLAME,
                                target.getX() + Math.cos(a) * ringRadius,
                                target.getY() + 0.2,
                                target.getZ() + Math.sin(a) * ringRadius,
                                1, 0, 0, 0, 0);
                    }
                }
                // Countdown
                if (ticks % 20 == 0 && owner.isOnline()) {
                    owner.sendActionBar(Component.text(type.label + " in " + (ticks / 20) + "s",
                            type.color));
                    w.playSound(target, Sound.BLOCK_NOTE_BLOCK_PLING, 2f, 1.5f);
                }
                ticks--;
            }
        }.runTaskTimer(this, 0L, 1L);
    }

    private void execute(Player owner, StrikeType type, Location target, Location pearlDest) {
        switch (type) {
            case NUKE -> nuke(owner, target);
            case STAB -> stab(owner, target);
            case PEARL -> pearl(owner, pearlDest);
        }
    }

    private void nuke(Player owner, Location c) {
        World w = c.getWorld();
        Player src = owner.isOnline() ? owner : null;
        float power = (float) getConfig().getDouble("nuke.power", 30.0);
        int tntCount = getConfig().getInt("nuke.tnt-count", 60);
        double radius = getConfig().getDouble("nuke.radius", 12.0);

        w.strikeLightningEffect(c);
        w.spawnParticle(Particle.EXPLOSION_EMITTER, c, 20, 5, 3, 5, 0);
        w.playSound(c, Sound.ENTITY_GENERIC_EXPLODE, 20f, 0.5f);
        w.createExplosion(c, power, true, true, src);

        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int i = 0; i < tntCount; i++) {
            Location l = c.clone().add(
                    (r.nextDouble() * 2 - 1) * radius,
                    1 + r.nextDouble() * 5,
                    (r.nextDouble() * 2 - 1) * radius);
            TNTPrimed tnt = w.spawn(l, TNTPrimed.class);
            tnt.setFuseTicks(10 + r.nextInt(30));
            tnt.setVelocity(new Vector(
                    (r.nextDouble() - 0.5) * 0.6,
                    0.6 + r.nextDouble() * 0.8,
                    (r.nextDouble() - 0.5) * 0.6));
            if (src != null) tnt.setSource(src);
        }
    }

    private void stab(Player owner, Location top) {
        World w = top.getWorld();
        Player src = owner.isOnline() ? owner : null;
        float power = (float) getConfig().getDouble("stab.power", 6.0);
        int step = Math.max(1, getConfig().getInt("stab.step", 3));

        w.strikeLightningEffect(top);
        w.playSound(top, Sound.ENTITY_GENERIC_EXPLODE, 15f, 0.7f);

        new BukkitRunnable() {
            double y = top.getY();

            @Override
            public void run() {
                if (y <= w.getMinHeight()) {
                    cancel();
                    return;
                }
                Location l = new Location(w, top.getX(), y, top.getZ());
                w.createExplosion(l, power, false, true, src);
                w.spawnParticle(Particle.EXPLOSION, l, 3, 0.5, 0.5, 0.5, 0);
                y -= step;
            }
        }.runTaskTimer(this, 0L, 1L);
    }

    private void pearl(Player owner, Location dest) {
        if (!owner.isOnline()) return;
        World w = dest.getWorld();
        w.spawnParticle(Particle.PORTAL, owner.getLocation().add(0, 1, 0), 60, 0.4, 0.8, 0.4, 0.5);
        Location d = dest.clone();
        d.setYaw(owner.getLocation().getYaw());
        d.setPitch(owner.getLocation().getPitch());
        owner.teleport(d, PlayerTeleportEvent.TeleportCause.ENDER_PEARL);
        w.spawnParticle(Particle.PORTAL, d.clone().add(0, 1, 0), 60, 0.4, 0.8, 0.4, 0.5);
        w.playSound(d, Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 1f);
    }
}
