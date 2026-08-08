package me.Lastlys.vcon;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.entity.ThrownPotion;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.*;

public class HunterAbilities implements Listener {

    private final JavaPlugin plugin;
    private final Map<UUID, Long> grenadeCooldowns = new HashMap<>();
    private final Map<UUID, Long> totemCooldowns = new HashMap<>();

    public HunterAbilities(JavaPlugin plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        registerRecipes();
    }

    // ===== РЕГИСТРАЦИЯ РЕЦЕПТОВ =====
    public void registerRecipes() {
        try {
            // Серебряный меч
            ItemStack silverSword = createSilverSword();
            ShapedRecipe swordRecipe = new ShapedRecipe(new NamespacedKey(plugin, "silver_sword"), silverSword);
            swordRecipe.shape(
                    "GGG",
                    " I ",
                    " A "
            );
            swordRecipe.setIngredient('G', Material.GOLD_INGOT);
            swordRecipe.setIngredient('I', Material.IRON_INGOT);
            swordRecipe.setIngredient('A', Material.DIAMOND);
            plugin.getServer().addRecipe(swordRecipe);

            // Граната света
            ItemStack lightGrenade = createLightGrenade();
            ShapedRecipe grenadeRecipe = new ShapedRecipe(new NamespacedKey(plugin, "light_grenade"), lightGrenade);
            grenadeRecipe.shape(
                    " G ",
                    " S ",
                    " P "
            );
            grenadeRecipe.setIngredient('G', Material.GOLD_BLOCK);
            grenadeRecipe.setIngredient('S', Material.GLOWSTONE_DUST);
            grenadeRecipe.setIngredient('P', Material.GUNPOWDER);
            plugin.getServer().addRecipe(grenadeRecipe);

            // Тотем развоплощения
            ItemStack displacementTotem = createDisplacementTotem();
            ShapedRecipe totemRecipe = new ShapedRecipe(new NamespacedKey(plugin, "displacement_totem"), displacementTotem);
            totemRecipe.shape(
                    " G ",
                    "TAB",
                    " S "
            );
            totemRecipe.setIngredient('G', Material.GOLD_BLOCK);
            totemRecipe.setIngredient('T', Material.TOTEM_OF_UNDYING);
            totemRecipe.setIngredient('A', Material.DIAMOND_BLOCK);
            totemRecipe.setIngredient('B', Material.BOOK);
            totemRecipe.setIngredient('S', Material.GLOWSTONE_DUST);
            plugin.getServer().addRecipe(totemRecipe);

            plugin.getLogger().info("[Hunter] Рецепты охотников зарегистрированы!");
        } catch (Exception e) {
            plugin.getLogger().warning("[Hunter] Ошибка регистрации рецептов: " + e.getMessage());
        }
    }

    // ===== СОЗДАНИЕ ПРЕДМЕТОВ =====

    private ItemStack createSilverSword() {
        ItemStack item = new ItemStack(Material.IRON_SWORD, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§b§lСеребряный меч");
            meta.setLore(Arrays.asList(
                    "§7Наносит §c§lx2 §7урона вампирам",
                    "§7Только для охотников"
            ));
            meta.setUnbreakable(true);
            item.setItemMeta(meta);
        }
        return item;
    }

    private ItemStack createLightGrenade() {
        ItemStack item = new ItemStack(Material.SPLASH_POTION, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§6§lГраната света");
            meta.setLore(Arrays.asList(
                    "§7При броске создаёт стену",
                    "§7из огня на 15 секунд",
                    "§7Толщина: 3 блока",
                    "§7Поджигает вампиров",
                    "§7Кулдаун: 30 секунд",
                    "§7Только для охотников"
            ));
            item.setItemMeta(meta);
        }
        return item;
    }

    private ItemStack createDisplacementTotem() {
        ItemStack item = new ItemStack(Material.TOTEM_OF_UNDYING, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§d§lТотем развоплощения");
            meta.setLore(Arrays.asList(
                    "§7Телепортирует к ближайшему",
                    "§7не-вампиру в радиусе 400 блоков",
                    "§7Кулдаун: 60 секунд",
                    "§7Расходуется при использовании",
                    "§7Только для охотников"
            ));
            item.setItemMeta(meta);
        }
        return item;
    }

    // ===== ЗАПРЕТ КРАФТА ДЛЯ ВАМПИРОВ =====
    @EventHandler
    public void onCraft(CraftItemEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        ItemStack result = event.getCurrentItem();
        if (result == null || !result.hasItemMeta()) return;

        ItemMeta meta = result.getItemMeta();
        if (meta == null || meta.getDisplayName() == null) return;

        String name = meta.getDisplayName();
        if (!name.contains("Серебряный меч") &&
                !name.contains("Граната света") &&
                !name.contains("Тотем развоплощения")) return;

        Vcon vcon = (Vcon) plugin;
        if (vcon.getVampireInfectionTime().containsKey(player.getUniqueId())) {
            event.setCancelled(true);
            player.sendMessage("§cВампиры не могут крафтить предметы охотников!");
        }
    }

    // ===== УВЕЛИЧЕННЫЙ УРОН ОТ МЕЧА =====
    @EventHandler
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player attacker)) return;
        if (!(event.getEntity() instanceof Player target)) return;

        ItemStack weapon = attacker.getInventory().getItemInMainHand();
        if (weapon == null || !weapon.hasItemMeta()) return;

        ItemMeta meta = weapon.getItemMeta();
        if (meta == null || meta.getDisplayName() == null) return;

        if (!meta.getDisplayName().contains("Серебряный меч")) return;

        Vcon vcon = (Vcon) plugin;

        if (vcon.getVampireInfectionTime().containsKey(attacker.getUniqueId())) {
            attacker.sendMessage("§cВампиры не могут использовать серебряный меч!");
            event.setCancelled(true);
            return;
        }

        if (vcon.getVampireInfectionTime().containsKey(target.getUniqueId())) {
            event.setDamage(event.getDamage() * 2.0);
            target.sendMessage("§c§lТы получил двойной урон от серебряного меча!");
        }
    }

    // ===== БРОСОК ГРАНАТЫ =====
    @EventHandler
    public void onGrenadeThrow(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        ItemStack item = event.getItem();

        if (item == null || !item.hasItemMeta()) return;
        if (item.getType() != Material.SPLASH_POTION) return;
        if (!item.getItemMeta().hasDisplayName()) return;
        if (!item.getItemMeta().getDisplayName().contains("Граната света")) return;

        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;

        Vcon vcon = (Vcon) plugin;

        if (vcon.getVampireInfectionTime().containsKey(player.getUniqueId())) {
            player.sendMessage("§cВампиры не могут использовать гранату света!");
            event.setCancelled(true);
            return;
        }

        UUID uuid = player.getUniqueId();

        if (grenadeCooldowns.containsKey(uuid)) {
            long timeLeft = (grenadeCooldowns.get(uuid) + 30000) - System.currentTimeMillis();
            if (timeLeft > 0) {
                player.sendMessage("§cКулдаун: " + (timeLeft / 1000) + " секунд");
                return;
            }
        }

        ThrownPotion potion = player.launchProjectile(ThrownPotion.class);
        potion.setItem(item);

        if (item.getAmount() > 1) {
            item.setAmount(item.getAmount() - 1);
        } else {
            player.getInventory().removeItem(item);
        }

        grenadeCooldowns.put(uuid, System.currentTimeMillis());

        player.sendMessage("§aГраната света брошена!");
        event.setCancelled(true);
    }

    // ===== СТЕНА ИЗ ОГНЯ =====
    @EventHandler
    public void onGrenadeHit(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof ThrownPotion potion)) return;

        ItemStack item = potion.getItem();
        if (item == null || !item.hasItemMeta()) return;
        if (!item.getItemMeta().hasDisplayName()) return;
        if (!item.getItemMeta().getDisplayName().contains("Граната света")) return;

        if (!(potion.getShooter() instanceof Player shooter)) return;

        Location hitLoc = potion.getLocation();
        World world = hitLoc.getWorld();
        if (world == null) return;

        float yaw = shooter.getLocation().getYaw();
        double yawRad = Math.toRadians(yaw);

        double dirX = -Math.sin(yawRad);
        double dirZ = Math.cos(yawRad);

        double perpX = Math.cos(yawRad);
        double perpZ = Math.sin(yawRad);

        Map<Location, Material> originalBlocks = new HashMap<>();

        for (int d = -5; d <= 5; d++) {
            for (int y = 0; y <= 3; y++) {
                for (int t = -1; t <= 1; t++) {
                    double x = hitLoc.getX() + perpX * d + dirX * t;
                    double z = hitLoc.getZ() + perpZ * d + dirZ * t;
                    double yPos = hitLoc.getY() + y;

                    Location loc = new Location(world, x, yPos, z);
                    if (world.getBlockAt(loc).getType() != Material.BEDROCK) {
                        originalBlocks.put(loc, world.getBlockAt(loc).getType());
                        world.getBlockAt(loc).setType(Material.FIRE);
                    }
                }
            }
        }

        new BukkitRunnable() {
            int ticks = 0;

            @Override
            public void run() {
                if (ticks >= 300) {
                    for (Map.Entry<Location, Material> entry : originalBlocks.entrySet()) {
                        if (entry.getValue() != Material.FIRE) {
                            entry.getKey().getBlock().setType(entry.getValue());
                        } else {
                            entry.getKey().getBlock().setType(Material.AIR);
                        }
                    }
                    this.cancel();
                    return;
                }

                for (int d = -5; d <= 5; d++) {
                    for (int y = 0; y <= 3; y++) {
                        for (int t = -1; t <= 1; t++) {
                            double x = hitLoc.getX() + perpX * d + dirX * t;
                            double z = hitLoc.getZ() + perpZ * d + dirZ * t;
                            double yPos = hitLoc.getY() + y;
                            Location loc = new Location(world, x, yPos, z);

                            if (world.getBlockAt(loc).getType() == Material.AIR) {
                                world.getBlockAt(loc).setType(Material.FIRE);
                            }
                            world.spawnParticle(Particle.SMOKE, loc.clone().add(0.5, 0.5, 0.5), 2, 0.1, 0.1, 0.1, 0);
                            world.spawnParticle(Particle.FLAME, loc.clone().add(0.5, 0.5, 0.5), 1, 0.1, 0.1, 0.1, 0);
                        }
                    }
                }

                Vcon vcon = (Vcon) plugin;
                for (org.bukkit.entity.Entity entity : world.getNearbyEntities(hitLoc, 10.0, 5.0, 10.0)) {
                    if (entity instanceof Player p) {
                        if (vcon.getVampireInfectionTime().containsKey(p.getUniqueId())) {
                            double dist = p.getLocation().distance(hitLoc);
                            if (dist < 8.0) {
                                p.setFireTicks(40);
                                p.sendMessage("§c§lТы подожжён святым огнём!");
                            }
                        }
                    }
                }

                ticks += 20;
            }
        }.runTaskTimer(plugin, 0L, 20L);

        potion.remove();
    }

    // ===== ТОТЕМ РАЗВОПЛОЩЕНИЯ =====
    @EventHandler
    public void onTotemUse(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        ItemStack item = event.getItem();

        if (item == null || !item.hasItemMeta()) return;
        if (item.getType() != Material.TOTEM_OF_UNDYING) return;
        if (!item.getItemMeta().hasDisplayName()) return;
        if (!item.getItemMeta().getDisplayName().contains("Тотем развоплощения")) return;

        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;

        Vcon vcon = (Vcon) plugin;

        if (vcon.getVampireInfectionTime().containsKey(player.getUniqueId())) {
            player.sendMessage("§cВампиры не могут использовать тотем развоплощения!");
            event.setCancelled(true);
            return;
        }

        UUID uuid = player.getUniqueId();

        if (totemCooldowns.containsKey(uuid)) {
            long timeLeft = (totemCooldowns.get(uuid) + 60000) - System.currentTimeMillis();
            if (timeLeft > 0) {
                player.sendMessage("§cКулдаун: " + (timeLeft / 1000) + " секунд");
                return;
            }
        }

        Player target = null;
        double minDist = 400.0;

        for (Player p : plugin.getServer().getOnlinePlayers()) {
            if (p.equals(player)) continue;
            if (vcon.getVampireInfectionTime().containsKey(p.getUniqueId())) continue;

            double dist = player.getLocation().distance(p.getLocation());
            if (dist < minDist) {
                minDist = dist;
                target = p;
            }
        }

        if (target == null) {
            player.sendMessage("§cНет не-вампиров в радиусе 400 блоков!");
            return;
        }

        player.teleport(target.getLocation().add(0, 1, 0));
        player.sendMessage("§aТы телепортировался к " + target.getName() + "!");

        if (item.getAmount() > 1) {
            item.setAmount(item.getAmount() - 1);
        } else {
            player.getInventory().removeItem(item);
        }

        totemCooldowns.put(uuid, System.currentTimeMillis());
        event.setCancelled(true);
    }
}