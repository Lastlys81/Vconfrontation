package me.Lastlys.vcon;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Bat;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.*;

public class VampireAbilities implements Listener {

    private final JavaPlugin plugin;
    private final Map<UUID, Long> cooldowns = new HashMap<>();
    private final Map<UUID, Integer> batTaskIds = new HashMap<>();
    private final Map<UUID, Long> bloodWaveCooldowns = new HashMap<>();

    public VampireAbilities(JavaPlugin plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    // ===== РЕГИСТРАЦИЯ РЕЦЕПТОВ =====
    public void registerRecipe() {
        try {
            // Удаляем старые рецепты
            plugin.getServer().removeRecipe(new NamespacedKey(plugin, "night_wings"));
            plugin.getServer().removeRecipe(new NamespacedKey(plugin, "blood_shard"));

            // Рецепт Ночных крыльев
            ItemStack nightWings = createNightWings();
            ShapedRecipe recipe1 = new ShapedRecipe(new NamespacedKey(plugin, "night_wings"), nightWings);
            recipe1.shape(
                    "RAR",
                    "AMA",
                    "RKR"
            );
            recipe1.setIngredient('R', Material.REDSTONE);
            recipe1.setIngredient('A', Material.DIAMOND);
            recipe1.setIngredient('M', Material.FERMENTED_SPIDER_EYE);
            recipe1.setIngredient('K', Material.RED_DYE);
            plugin.getServer().addRecipe(recipe1);

            // Рецепт Осколка крови
            ItemStack bloodShard = createBloodShard();
            ShapedRecipe recipe2 = new ShapedRecipe(new NamespacedKey(plugin, "blood_shard"), bloodShard);
            recipe2.shape(
                    "GPG",
                    " R ",
                    "KGK"
            );
            recipe2.setIngredient('G', Material.GOLD_INGOT);
            recipe2.setIngredient('P', Material.SPIDER_EYE);
            recipe2.setIngredient('R', Material.REDSTONE);
            recipe2.setIngredient('K', Material.RED_DYE);
            plugin.getServer().addRecipe(recipe2);

            plugin.getLogger().info("[Vcon] Рецепты успешно зарегистрированы!");
        } catch (Exception e) {
            plugin.getLogger().warning("[Vcon] Ошибка при регистрации рецептов: " + e.getMessage());
            e.printStackTrace();
        }
    }

    // ===== СОЗДАНИЕ НОЧНЫХ КРЫЛЬЕВ =====
    private ItemStack createNightWings() {
        ItemStack item = new ItemStack(Material.GUSTER_POTTERY_SHERD, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text("Ночные крылья")
                    .color(TextColor.color(0xFFAA00))
                    .decoration(TextDecoration.BOLD, true));
            meta.lore(Arrays.asList(
                    Component.text("Позволяет превратиться в летучую мышь").color(TextColor.color(0xAAAAAA)),
                    Component.text("на 5 секунд.").color(TextColor.color(0xAAAAAA)),
                    Component.text("Кулдаун: 30 секунд.").color(TextColor.color(0xAAAAAA)),
                    Component.empty(),
                    Component.text("Только для вампиров").color(TextColor.color(0x555555)).decoration(TextDecoration.ITALIC, true)
            ));
            item.setItemMeta(meta);
        }
        return item;
    }

    // ===== СОЗДАНИЕ ОСКОЛКА КРОВИ =====
    private ItemStack createBloodShard() {
        ItemStack item = new ItemStack(Material.NETHER_WART, 3);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text("Осколок крови")
                    .color(TextColor.color(0xFF0000))
                    .decoration(TextDecoration.BOLD, true));
            meta.lore(Arrays.asList(
                    Component.text("Создаёт кровавую волну,").color(TextColor.color(0xAAAAAA)),
                    Component.text("отталкивающую всех существ.").color(TextColor.color(0xAAAAAA)),
                    Component.text("Радиус: 8 блоков").color(TextColor.color(0xAAAAAA)),
                    Component.text("Урон: 2 сердца").color(TextColor.color(0xAAAAAA)),
                    Component.text("Эффект: Слабость 5 сек").color(TextColor.color(0xAAAAAA)),
                    Component.text("Кулдаун: 5 секунд.").color(TextColor.color(0xAAAAAA)),
                    Component.empty(),
                    Component.text("Только для вампиров").color(TextColor.color(0x555555)).decoration(TextDecoration.ITALIC, true)
            ));
            item.setItemMeta(meta);
        }
        return item;
    }

    // ===== ЗАПРЕТ КРАФТА ДЛЯ НЕ-ВАМПИРОВ =====
    @EventHandler
    public void onCraft(CraftItemEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        ItemStack result = event.getCurrentItem();
        if (result == null || !result.hasItemMeta()) return;

        ItemMeta meta = result.getItemMeta();
        if (meta == null || meta.displayName() == null) return;

        String name = meta.displayName().toString();
        if (!name.contains("Ночные крылья") && !name.contains("Осколок крови")) return;

        Vcon vcon = (Vcon) plugin;
        if (!vcon.getVampireInfectionTime().containsKey(player.getUniqueId())) {
            event.setCancelled(true);
            player.sendMessage("§cТолько вампиры могут крафтить этот предмет!");
        }
    }

    // ===== ПРОВЕРКА — ИГРОК ВАМПИР? =====
    private boolean isVampire(Player player) {
        Vcon vcon = (Vcon) plugin;
        return vcon.getVampireInfectionTime().containsKey(player.getUniqueId());
    }

    // ===== ОБРАБОТКА ПКМ =====
    @EventHandler
    public void onItemUse(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        ItemStack item = event.getItem();

        if (item == null || !item.hasItemMeta()) return;

        ItemMeta meta = item.getItemMeta();
        if (meta == null || meta.displayName() == null) return;

        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;

        String name = meta.displayName().toString();

        // Ночные крылья
        if (name.contains("Ночные крылья")) {
            if (!isVampire(player)) {
                player.sendMessage("§cТолько вампиры могут использовать этот предмет!");
                return;
            }
            activateBatForm(player);
            return;
        }

        // Осколок крови
        if (name.contains("Осколок крови")) {
            if (!isVampire(player)) {
                player.sendMessage("§cТолько вампиры могут использовать этот предмет!");
                return;
            }
            activateBloodWave(player);
        }
    }

    // ===== КРОВАВАЯ ВОЛНА =====
    private void activateBloodWave(Player player) {
        UUID uuid = player.getUniqueId();

        if (bloodWaveCooldowns.containsKey(uuid)) {
            long timeLeft = (bloodWaveCooldowns.get(uuid) + 5000) - System.currentTimeMillis();
            if (timeLeft > 0) {
                player.sendMessage("§cКулдаун: " + (timeLeft / 1000) + " секунд");
                return;
            }
        }

        int entitiesPushed = 0;
        for (org.bukkit.entity.Entity entity : player.getNearbyEntities(8.0, 8.0, 8.0)) {
            if (entity instanceof LivingEntity target && !target.equals(player)) {
                Vector direction = target.getLocation().toVector().subtract(player.getLocation().toVector());
                direction.setY(0.5);
                direction.normalize().multiply(2.0);
                target.setVelocity(direction);

                target.damage(4.0, player);

                if (target instanceof Player targetPlayer) {
                    targetPlayer.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 100, 0, false, false));
                }

                entitiesPushed++;
            }
        }

        World world = player.getWorld();

        for (int i = 0; i < 50; i++) {
            double angle = 2 * Math.PI * i / 50;
            double radius = 8.0;
            double x = player.getLocation().getX() + radius * Math.cos(angle);
            double z = player.getLocation().getZ() + radius * Math.sin(angle);
            world.spawnParticle(Particle.DUST, x, player.getLocation().getY() + 1, z, 5, new Particle.DustOptions(Color.RED, 1.5f));
        }

        for (int i = 0; i < 30; i++) {
            double angle = 2 * Math.PI * i / 30;
            double radius = 2.0;
            double x = player.getLocation().getX() + radius * Math.cos(angle);
            double z = player.getLocation().getZ() + radius * Math.sin(angle);
            world.spawnParticle(Particle.DUST, x, player.getLocation().getY() + 0.5, z, 3, new Particle.DustOptions(Color.RED, 1.0f));
        }

        player.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 40, 0, false, false));

        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.0f, 0.5f);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_WITHER_SHOOT, 1.0f, 1.0f);

        bloodWaveCooldowns.put(uuid, System.currentTimeMillis());
        player.sendMessage("§c§lТы выпустил кровавую волну! (" + entitiesPushed + " существ)");
    }

    // ===== АКТИВАЦИЯ ЛЕТУЧЕЙ МЫШИ =====
    private void activateBatForm(Player player) {
        UUID uuid = player.getUniqueId();

        if (cooldowns.containsKey(uuid)) {
            long timeLeft = (cooldowns.get(uuid) + 30000) - System.currentTimeMillis();
            if (timeLeft > 0) {
                player.sendMessage("§cКулдаун: " + (timeLeft / 1000) + " секунд");
                return;
            }
        }

        player.sendMessage("§a§lТы превратился в летучую мышь!");

        boolean wasFlying = player.isFlying();
        boolean allowFlight = player.getAllowFlight();

        player.setAllowFlight(true);
        player.setFlying(true);

        player.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, 100, 0, false, false));
        player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 100, 1, false, false));
        player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 100, 0, false, false));

        Bat bat = player.getWorld().spawn(player.getLocation(), Bat.class);
        bat.setAwake(true);
        bat.setCustomName("§6" + player.getName() + " (мышь)");
        bat.setCustomNameVisible(true);

        int taskId = new BukkitRunnable() {
            int ticks = 0;
            final UUID playerId = uuid;

            @Override
            public void run() {
                Player p = plugin.getServer().getPlayer(playerId);
                if (p == null || !p.isOnline()) {
                    bat.remove();
                    this.cancel();
                    return;
                }

                if (ticks >= 100) {
                    p.setAllowFlight(allowFlight);
                    p.setFlying(wasFlying);
                    p.removePotionEffect(PotionEffectType.INVISIBILITY);
                    p.removePotionEffect(PotionEffectType.SPEED);
                    p.removePotionEffect(PotionEffectType.SLOW_FALLING);
                    bat.remove();
                    p.sendMessage("§aПревращение закончилось!");
                    cooldowns.put(playerId, System.currentTimeMillis());
                    batTaskIds.remove(playerId);
                    this.cancel();
                    return;
                }

                bat.teleport(p.getLocation().add(0, 0.5, 0));
                ticks += 2;
            }
        }.runTaskTimer(plugin, 0L, 2L).getTaskId();

        batTaskIds.put(uuid, taskId);
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        if (batTaskIds.containsKey(uuid)) {
            plugin.getServer().getScheduler().cancelTask(batTaskIds.get(uuid));
            batTaskIds.remove(uuid);
        }
    }
}