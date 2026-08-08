package me.Lastlys.vcon;

import org.bukkit.*;
import org.bukkit.entity.AreaEffectCloud;
import org.bukkit.entity.Player;
import org.bukkit.entity.ThrownPotion;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;

import java.util.*;

public class VampireCure implements Listener {

    private final JavaPlugin plugin;
    private final Map<UUID, Boolean> vampiresInHolyWater = new HashMap<>();

    public VampireCure(JavaPlugin plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        registerRecipe();
    }

    // ===== РЕГИСТРАЦИЯ РЕЦЕПТА =====
    public void registerRecipe() {
        ItemStack result = createHolyWater();

        ShapedRecipe recipe = new ShapedRecipe(new NamespacedKey(plugin, "holy_water"), result);
        recipe.shape(
                " P ",
                " M ",
                " H "
        );

        recipe.setIngredient('P', Material.PUFFERFISH);
        recipe.setIngredient('M', Material.MILK_BUCKET);
        recipe.setIngredient('H', Material.HONEY_BOTTLE);

        plugin.getServer().addRecipe(recipe);
        plugin.getLogger().info("[Vcon] Рецепт Святой воды зарегистрирован!");
    }

    // ===== СОЗДАНИЕ ПРЕДМЕТА =====
    private ItemStack createHolyWater() {
        ItemStack potion = new ItemStack(Material.SPLASH_POTION, 1);
        PotionMeta meta = (PotionMeta) potion.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§6Святая вода");
            meta.setLore(Arrays.asList(
                    "§7Создаёт область, в которой",
                    "§7вампиры обездвиживаются.",
                    "§7Можно вылечить золотым яблоком.",
                    "",
                    "§8§oТолько для не-вампиров"
            ));
            meta.setColor(Color.AQUA);
            meta.setBasePotionType(PotionType.WATER);
            potion.setItemMeta(meta);
        }
        return potion;
    }

    // ===== ЗАПРЕТ КРАФТА ДЛЯ ВАМПИРОВ =====
    @EventHandler
    public void onCraft(org.bukkit.event.inventory.CraftItemEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        ItemStack result = event.getCurrentItem();
        if (result == null || !result.hasItemMeta()) return;
        if (!result.getItemMeta().hasDisplayName()) return;
        if (!result.getItemMeta().getDisplayName().contains("Святая вода")) return;

        Vcon vcon = (Vcon) plugin;
        if (vcon.getVampireInfectionTime().containsKey(player.getUniqueId())) {
            event.setCancelled(true);
            player.sendMessage("§cВампиры не могут крафтить святую воду!");
        }
    }

    // ===== БРОСОК ЗЕЛЬЯ =====
    @EventHandler
    public void onPotionUse(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        ItemStack item = event.getItem();

        if (item == null || !item.hasItemMeta()) return;
        if (!item.getItemMeta().hasDisplayName()) return;
        if (!item.getItemMeta().getDisplayName().contains("Святая вода")) return;

        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;

        Vcon vcon = (Vcon) plugin;
        if (vcon.getVampireInfectionTime().containsKey(player.getUniqueId())) {
            player.sendMessage("§cВампиры не могут использовать святую воду!");
            event.setCancelled(true);
            return;
        }

        ThrownPotion thrownPotion = player.launchProjectile(ThrownPotion.class);
        thrownPotion.setItem(item);

        if (item.getAmount() > 1) {
            item.setAmount(item.getAmount() - 1);
        } else {
            player.getInventory().removeItem(item);
        }

        player.sendMessage("§aТы бросил святую воду!");
    }

    // ===== СОЗДАНИЕ ОБЛАСТИ ПРИ ПОПАДАНИИ =====
    @EventHandler
    public void onProjectileHit(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof ThrownPotion potion)) return;
        ItemStack item = potion.getItem();
        if (item == null || !item.hasItemMeta()) return;
        if (!item.getItemMeta().hasDisplayName()) return;
        if (!item.getItemMeta().getDisplayName().contains("Святая вода")) return;

        AreaEffectCloud cloud = potion.getWorld().spawn(potion.getLocation(), AreaEffectCloud.class);
        cloud.setDuration(200);
        cloud.setRadius(2.5f); // Уменьшил радиус
        cloud.setColor(Color.AQUA);
        cloud.setCustomName("§6Святая вода");
        cloud.setCustomNameVisible(true);
        cloud.setWaitTime(0);

        potion.remove();
    }

    // ===== ОБЕЗДВИЖИВАНИЕ ВАМПИРОВ В ОБЛАСТИ =====
    @EventHandler
    public void onPlayerMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();

        Vcon vcon = (Vcon) plugin;
        if (!vcon.getVampireInfectionTime().containsKey(uuid)) return;

        // Проверяем, есть ли область святой воды рядом
        boolean inHolyWater = false;
        AreaEffectCloud targetCloud = null;
        for (org.bukkit.entity.Entity entity : player.getNearbyEntities(3.0, 3.0, 3.0)) {
            if (entity instanceof AreaEffectCloud cloud) {
                if (cloud.getCustomName() != null && cloud.getCustomName().contains("Святая вода")) {
                    inHolyWater = true;
                    targetCloud = cloud;
                    break;
                }
            }
        }

        if (inHolyWater && targetCloud != null) {
            // Проверяем расстояние до центра области
            double distance = player.getLocation().distance(targetCloud.getLocation());
            if (distance > 2.5) {
                // Если вампир выходит за пределы области
                if (vampiresInHolyWater.containsKey(uuid) && vampiresInHolyWater.get(uuid)) {
                    vampiresInHolyWater.remove(uuid);
                    player.removePotionEffect(PotionEffectType.SLOWNESS);
                    player.removePotionEffect(PotionEffectType.BLINDNESS);
                    player.removePotionEffect(PotionEffectType.JUMP_BOOST);
                    player.sendMessage("§aТы покинул область святой воды!");
                }
                return;
            }

            // В области
            if (!vampiresInHolyWater.containsKey(uuid) || !vampiresInHolyWater.get(uuid)) {
                vampiresInHolyWater.put(uuid, true);
                player.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 220, 255, false, false));
                player.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 220, 0, false, false));
                player.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, 220, 128, false, false));
                player.sendMessage("§c§lТы в области святой воды! Ты обездвижен!");
            }

            // Отменяем движение по горизонтали, но разрешаем падение
            Location from = event.getFrom();
            Location to = event.getTo();
            if (to != null) {
                // Разрешаем движение только по Y (падение)
                if (from.getX() != to.getX() || from.getZ() != to.getZ()) {
                    Location newLoc = from.clone();
                    newLoc.setY(to.getY()); // Разрешаем падать
                    event.setTo(newLoc);
                }
            }
        } else {
            // Если вышел из области
            if (vampiresInHolyWater.containsKey(uuid) && vampiresInHolyWater.get(uuid)) {
                vampiresInHolyWater.remove(uuid);
                player.removePotionEffect(PotionEffectType.SLOWNESS);
                player.removePotionEffect(PotionEffectType.BLINDNESS);
                player.removePotionEffect(PotionEffectType.JUMP_BOOST);
                player.sendMessage("§aТы покинул область святой воды!");
            }
        }
    }

    // ===== ЛЕЧЕНИЕ ЗОЛОТЫМ ЯБЛОКОМ =====
    @EventHandler
    public void onGoldenAppleUse(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        ItemStack item = event.getItem();

        if (item == null || item.getType() != Material.GOLDEN_APPLE) return;
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;

        Vcon vcon = (Vcon) plugin;

        // Ищем вампира рядом (в радиусе 3 блоков)
        Player targetVampire = null;
        for (org.bukkit.entity.Entity entity : player.getNearbyEntities(3.0, 3.0, 3.0)) {
            if (entity instanceof Player p) {
                if (vcon.getVampireInfectionTime().containsKey(p.getUniqueId())) {
                    targetVampire = p;
                    break;
                }
            }
        }

        if (targetVampire == null) {
            player.sendMessage("§cРядом нет вампира для лечения!");
            return;
        }

        // Проверяем, есть ли область святой воды рядом с вампиром
        boolean inHolyWater = false;
        AreaEffectCloud targetCloud = null;
        for (org.bukkit.entity.Entity entity : targetVampire.getNearbyEntities(4.0, 4.0, 4.0)) {
            if (entity instanceof AreaEffectCloud cloud) {
                if (cloud.getCustomName() != null && cloud.getCustomName().contains("Святая вода")) {
                    inHolyWater = true;
                    targetCloud = cloud;
                    break;
                }
            }
        }

        if (!inHolyWater || targetCloud == null) {
            player.sendMessage("§cВампир должен стоять в области святой воды!");
            return;
        }

        // Лечение
        vcon.getVampireInfectionTime().remove(targetVampire.getUniqueId());
        targetVampire.removePotionEffect(PotionEffectType.MINING_FATIGUE);
        targetVampire.removePotionEffect(PotionEffectType.REGENERATION);
        targetVampire.removePotionEffect(PotionEffectType.NIGHT_VISION);
        targetVampire.removePotionEffect(PotionEffectType.SPEED);
        targetVampire.removePotionEffect(PotionEffectType.JUMP_BOOST);
        targetVampire.removePotionEffect(PotionEffectType.SLOWNESS);
        targetVampire.removePotionEffect(PotionEffectType.BLINDNESS);
        targetVampire.setFireTicks(0);

        // Удаляем область
        targetCloud.remove();

        // Расходуем яблоко у того, кто кликнул
        if (item.getAmount() > 1) {
            item.setAmount(item.getAmount() - 1);
        } else {
            player.getInventory().removeItem(item);
        }

        targetVampire.sendMessage("§a§lТы был исцелён! Вампиризм снят!");
        player.sendMessage("§aТы исцелил " + targetVampire.getName() + "!");
    }

    // ===== ЗАПРЕТ НА ПИТЬЁ СВЯТОЙ ВОДЫ =====
    @EventHandler
    public void onDrink(PlayerItemConsumeEvent event) {
        Player player = event.getPlayer();
        ItemStack item = event.getItem();

        if (item == null || !item.hasItemMeta()) return;
        if (!item.getItemMeta().hasDisplayName()) return;
        if (!item.getItemMeta().getDisplayName().contains("Святая вода")) return;

        Vcon vcon = (Vcon) plugin;
        if (vcon.getVampireInfectionTime().containsKey(player.getUniqueId())) {
            event.setCancelled(true);
            player.sendMessage("§cВампиры не могут пить святую воду!");
        }
    }

    // ===== СНЯТИЕ ЭФФЕКТОВ ПРИ ВЫХОДЕ =====
    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        vampiresInHolyWater.remove(uuid);
    }
}