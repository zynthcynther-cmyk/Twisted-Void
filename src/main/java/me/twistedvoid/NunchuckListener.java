package me.twistedvoid;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.inventory.FurnaceBurnEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.inventory.PrepareSmithingEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitTask;

public final class NunchuckListener implements Listener {
    private static final int MAX_FLIGHT_TICKS = 40;

    private final TwistedVoidPlugin plugin;
    private final Nunchucks nunchucks;
    /** Projectile id -> the item that is currently in the air. */
    private final Map<UUID, Flight> flights = new HashMap<>();
    private final Map<UUID, Long> cooldowns = new HashMap<>();
    private boolean applyingThrownHit;

    private static final class Flight {
        UUID owner;
        ItemStack item;
        NunchuckTier tier;
        Snowball projectile;
        BukkitTask task;
        int age;
    }

    public NunchuckListener(TwistedVoidPlugin plugin, Nunchucks nunchucks) {
        this.plugin = plugin;
        this.nunchucks = nunchucks;
    }

    // ---- throwing ----

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;
        Player player = event.getPlayer();
        ItemStack held = player.getInventory().getItemInMainHand();
        NunchuckTier tier = nunchucks.tierOf(held);
        if (tier == null || player.getGameMode() == GameMode.SPECTATOR) return;
        if (event.useItemInHand() == Event.Result.DENY) return;

        Block block = event.getClickedBlock();
        if (block != null && block.getType().isInteractable() && !player.isSneaking()) return;

        long now = System.currentTimeMillis();
        if (now < cooldowns.getOrDefault(player.getUniqueId(), 0L)) return;
        long cooldown = (long) (plugin.getConfig().getDouble("nunchucks.throw-cooldown-seconds", 1.0) * 1000);
        cooldowns.put(player.getUniqueId(), now + cooldown);
        event.setCancelled(true);

        ItemStack thrown = held.clone();
        double speed = plugin.getConfig().getDouble("nunchucks.throw-speed", 1.8);
        Snowball ball = player.launchProjectile(Snowball.class,
                player.getEyeLocation().getDirection().multiply(speed));
        if (!ball.isValid()) return;       // another plugin blocked the launch
        ball.setItem(thrown);
        ball.setPersistent(false);
        player.getInventory().setItemInMainHand(null);

        Flight flight = new Flight();
        flight.owner = player.getUniqueId();
        flight.item = thrown;
        flight.tier = tier;
        flight.projectile = ball;
        UUID id = ball.getUniqueId();
        flights.put(id, flight);
        // Safety net: the item comes back even if the projectile never hits anything.
        flight.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!ball.isValid() || ++flight.age >= MAX_FLIGHT_TICKS) finish(id, false);
        }, 1L, 1L);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.0f, 1.4f);
    }

    @EventHandler
    public void onHit(ProjectileHitEvent event) {
        UUID id = event.getEntity().getUniqueId();
        Flight flight = flights.get(id);
        if (flight == null) return;
        event.setCancelled(true);          // no normal snowball effects

        boolean hurt = false;
        Entity target = event.getHitEntity();
        Player owner = Bukkit.getPlayer(flight.owner);
        if (owner != null && target instanceof LivingEntity living && !target.equals(owner)) {
            DamageSource source = DamageSource.builder(DamageType.THROWN)
                    .withCausingEntity(owner)
                    .withDirectEntity(flight.projectile)
                    .build();
            double before = living.getHealth();
            applyingThrownHit = true;
            try {
                living.damage(flight.tier.thrown, source);
            } finally {
                applyingThrownHit = false;
            }
            hurt = living.getHealth() < before;
            living.getWorld().playSound(living.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 1.0f, 0.8f);
        }
        finish(id, hurt);
    }

    /** Ends a throw: applies wear and gives the item back exactly once. */
    private void finish(UUID id, boolean wear) {
        Flight flight = flights.remove(id);
        if (flight == null) return;
        flight.task.cancel();
        Location last = flight.projectile.getLocation();
        flight.projectile.remove();

        Player owner = Bukkit.getPlayer(flight.owner);
        ItemStack item = flight.item;
        if (wear && (owner == null || owner.getGameMode() != GameMode.CREATIVE)) {
            ItemMeta meta = item.getItemMeta();
            Damageable damageable = (Damageable) meta;
            damageable.setDamage(damageable.getDamage() + 1);
            item.setItemMeta(meta);
            if (damageable.getDamage() >= flight.tier.durability) {
                if (owner != null) owner.playSound(owner.getLocation(), Sound.ENTITY_ITEM_BREAK, 1.0f, 1.0f);
                return;
            }
        }

        if (owner == null) {
            last.getWorld().dropItemNaturally(last, item);
        } else if (owner.isDead()) {
            owner.getWorld().dropItemNaturally(owner.getLocation(), item);
        } else {
            if (owner.getInventory().getItemInMainHand().isEmpty()) {
                owner.getInventory().setItemInMainHand(item);
            } else {
                for (ItemStack left : owner.getInventory().addItem(item).values()) {
                    owner.getWorld().dropItemNaturally(owner.getLocation(), left);
                }
            }
            owner.playSound(owner.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.8f, 0.8f);
        }
    }

    public void returnAll() {
        for (UUID id : new ArrayList<>(flights.keySet())) finish(id, false);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent event) {
        UUID player = event.getPlayer().getUniqueId();
        for (Map.Entry<UUID, Flight> entry : new ArrayList<>(flights.entrySet())) {
            if (entry.getValue().owner.equals(player)) finish(entry.getKey(), false);
        }
        cooldowns.remove(player);
    }

    // ---- melee wear ----

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMelee(EntityDamageByEntityEvent event) {
        if (applyingThrownHit || event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
        if (!(event.getDamager() instanceof Player player) || !(event.getEntity() instanceof LivingEntity)) return;
        if (player.getGameMode() == GameMode.CREATIVE) return;
        if (nunchucks.tierOf(player.getInventory().getItemInMainHand()) == null) return;
        player.damageItemStack(EquipmentSlot.HAND, 1);
    }

    // ---- stop nunchucks being used as ordinary sticks ----

    @EventHandler
    public void onCraft(PrepareItemCraftEvent event) {
        for (ItemStack item : event.getInventory().getMatrix()) {
            if (nunchucks.tierOf(item) != null) {
                event.getInventory().setResult(null);
                return;
            }
        }
    }

    @EventHandler
    public void onFuel(FurnaceBurnEvent event) {
        if (nunchucks.tierOf(event.getFuel()) != null) event.setCancelled(true);
    }

    // ---- netherite ----

    @EventHandler
    public void onSmithing(PrepareSmithingEvent event) {
        ItemStack base = event.getInventory().getItem(1);
        NunchuckTier baseTier = nunchucks.tierOf(base);
        ItemStack result = event.getResult();
        boolean netheriteResult = nunchucks.tierOf(result) == NunchuckTier.NETHERITE;

        if (baseTier == NunchuckTier.DIAMOND && netheriteResult) {
            ItemStack upgraded = nunchucks.create(NunchuckTier.NETHERITE);
            upgraded.addUnsafeEnchantments(base.getEnchantments());
            ItemMeta meta = upgraded.getItemMeta();
            ((Damageable) meta).setDamage(((Damageable) base.getItemMeta()).getDamage());
            upgraded.setItemMeta(meta);
            event.setResult(upgraded);
        } else if (netheriteResult || baseTier != null) {
            event.setResult(null);         // plain sticks or the wrong tier
        }
    }

    /** Dropped netherite nunchucks survive fire and lava, like other netherite gear. */
    @EventHandler(ignoreCancelled = true)
    public void onItemBurn(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Item item)) return;
        if (nunchucks.tierOf(item.getItemStack()) != NunchuckTier.NETHERITE) return;
        switch (event.getCause()) {
            case FIRE, FIRE_TICK, LAVA -> event.setCancelled(true);
            default -> { }
        }
    }
}
