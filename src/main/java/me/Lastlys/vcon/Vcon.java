package me.Lastlys.vcon;

import org.bukkit.*;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scoreboard.*;

import java.util.*;

public final class Vcon extends JavaPlugin implements Listener {

    private final Map<UUID, Long> vampireInfectionTime = new HashMap<>();
    private final Map<UUID, Integer> vampireDays = new HashMap<>();
    private VampireAbilities abilities;

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getScheduler().runTaskTimer(this, this::checkVampires, 0L, 100L);
        getServer().getScheduler().runTaskTimer(this, this::updateScoreboard, 0L, 20L);
        getServer().getScheduler().runTaskTimer(this, this::applyRegeneration, 0L, 40L);
        getServer().getScheduler().runTaskTimer(this, this::applyVampireEffectsCheck, 0L, 40L);

        abilities = new VampireAbilities(this);
        abilities.registerRecipe();

        new VampireCure(this);
        new HunterAbilities(this);

        getLogger().info("[Vcon] Плагин загружен!");
    }

    @Override
    public void onDisable() {
        getLogger().info("[Vcon] Плагин выгружен!");
    }

    public Map<UUID, Long> getVampireInfectionTime() {
        return vampireInfectionTime;
    }

    // ===== ПРОВЕРКА ВАМПИРОВ =====
    private void checkVampires() {
        for (Player player : getServer().getOnlinePlayers()) {
            UUID uuid = player.getUniqueId();
            if (!vampireInfectionTime.containsKey(uuid)) continue;

            long infectedAt = vampireInfectionTime.get(uuid);
            long now = System.currentTimeMillis();
            long millisSinceInfection = now - infectedAt;
            long daysSinceInfection = millisSinceInfection / (1000 * 60 * 20);

            vampireDays.put(uuid, (int) daysSinceInfection);

            if (!isInSunlight(player)) continue;

            if (daysSinceInfection == 1) {
                player.addPotionEffect(new PotionEffect(PotionEffectType.MINING_FATIGUE, 200, 0, false, false));
            } else if (daysSinceInfection >= 2) {
                player.setFireTicks(100);
                player.damage(1.0);
            }
        }
    }

    // ===== РЕГЕНЕРАЦИЯ (пассивная, с 0-го дня) =====
    private void applyRegeneration() {
        for (Player player : getServer().getOnlinePlayers()) {
            UUID uuid = player.getUniqueId();
            if (!vampireInfectionTime.containsKey(uuid)) continue;

            player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 600, 0, false, false));
        }
    }

    // ===== ЭФФЕКТЫ ДЛЯ 3+ ДНЕЙ =====
    private void applyVampireEffectsCheck() {
        for (Player player : getServer().getOnlinePlayers()) {
            UUID uuid = player.getUniqueId();
            if (!vampireInfectionTime.containsKey(uuid)) continue;

            long daysSinceInfection = (System.currentTimeMillis() - vampireInfectionTime.get(uuid)) / (1000 * 60 * 20);
            if (daysSinceInfection < 2) continue;

            player.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, 600, 0, false, false));
            player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 600, 0, false, false));
            player.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, 600, 1, false, false));
        }
    }

    // ===== ТАБЛИЧКА =====
    private void updateScoreboard() {
        for (Player player : getServer().getOnlinePlayers()) {
            UUID uuid = player.getUniqueId();
            if (!vampireInfectionTime.containsKey(uuid)) {
                player.setScoreboard(getServer().getScoreboardManager().getNewScoreboard());
                continue;
            }

            ScoreboardManager manager = getServer().getScoreboardManager();
            Scoreboard board = manager.getNewScoreboard();
            Objective obj = board.registerNewObjective("vampire", "dummy", "§c§lВампир");
            obj.setDisplaySlot(DisplaySlot.SIDEBAR);

            int vampireCount = 0;
            for (Player p : getServer().getOnlinePlayers()) {
                if (vampireInfectionTime.containsKey(p.getUniqueId())) {
                    vampireCount++;
                }
            }

            int days = vampireDays.getOrDefault(uuid, 0);

            obj.getScore("§7━━━━━━━━━━━━━━").setScore(0);
            obj.getScore("§cВампиров: §f" + vampireCount).setScore(0);
            obj.getScore("§cДней: §f" + days).setScore(0);
            obj.getScore("§7━━━━━━━━━━━━━━").setScore(0);

            player.setScoreboard(board);
        }
    }

    // ===== МОБЫ НЕ АТАКУЮТ (3+ дней) =====
    @EventHandler
    public void onMobTarget(EntityTargetEvent event) {
        if (!(event.getTarget() instanceof Player player)) return;
        if (!(event.getEntity() instanceof Monster)) return;

        UUID uuid = player.getUniqueId();
        if (!vampireInfectionTime.containsKey(uuid)) return;

        long daysSinceInfection = (System.currentTimeMillis() - vampireInfectionTime.get(uuid)) / (1000 * 60 * 20);
        if (daysSinceInfection < 2) return;

        event.setCancelled(true);
        event.setTarget(null);
    }

    private boolean isInSunlight(Player player) {
        World world = player.getWorld();
        Location loc = player.getLocation();
        if (world.getEnvironment() != World.Environment.NORMAL) return false;
        if (loc.getBlockY() < world.getHighestBlockYAt(loc)) return false;
        return world.isClearWeather() && (world.getTime() < 12300 || world.getTime() > 23850);
    }

    // ===== СМЕРТЬ ДО 3-ГО ДНЯ =====
    @EventHandler
    public void onVampireDeath(EntityDeathEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        UUID uuid = player.getUniqueId();
        if (!vampireInfectionTime.containsKey(uuid)) return;

        long daysSinceInfection = (System.currentTimeMillis() - vampireInfectionTime.get(uuid)) / (1000 * 60 * 20);
        if (daysSinceInfection < 2) {
            vampireInfectionTime.remove(uuid);
            vampireDays.remove(uuid);
            player.removePotionEffect(PotionEffectType.MINING_FATIGUE);
            player.removePotionEffect(PotionEffectType.REGENERATION);
            player.removePotionEffect(PotionEffectType.NIGHT_VISION);
            player.removePotionEffect(PotionEffectType.SPEED);
            player.removePotionEffect(PotionEffectType.JUMP_BOOST);
            player.setFireTicks(0);
            player.sendMessage("§a§lТы умер до 3-го дня! Вампиризм снят!");
        }
    }

    // ===== ПЕРЕДАЧА ВАМПИРИЗМА (БЕЗ СООБЩЕНИЯ ДЛЯ ЖЕРТВЫ) =====
    @EventHandler
    public void onVampireAttack(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player attacker)) return;
        if (!(event.getEntity() instanceof Player victim)) return;
        UUID attackerId = attacker.getUniqueId();
        if (!vampireInfectionTime.containsKey(attackerId)) return;

        long daysSinceInfection = (System.currentTimeMillis() - vampireInfectionTime.get(attackerId)) / (1000 * 60 * 20);
        if (daysSinceInfection < 2) return;
        if (vampireInfectionTime.containsKey(victim.getUniqueId())) return;
        if (new Random().nextDouble() > 0.15) return;

        vampireInfectionTime.put(victim.getUniqueId(), System.currentTimeMillis());

        // Сообщение для жертвы — УБРАНО
        // Звуки для жертвы — УБРАНЫ
        // Титул на экране — УБРАН

        // Сообщение для вампира (чтобы он знал, что заразил)
        attacker.sendMessage("§aТы заразил " + victim.getName() + "!");
    }

    // ===== КОМАНДЫ =====
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!command.getName().equalsIgnoreCase("vcon")) return false;

        if (args.length == 0) {
            sender.sendMessage("§cИспользуй: /vcon help | /vcon craft | start | dovamp <ник> | notvamp <ник> | adddays <ник> <дни> | removedays <ник> <дни>");
            return true;
        }

        // ===== /vcon help =====
        if (args[0].equalsIgnoreCase("help")) {
            sender.sendMessage("§6§l=== Vcon Команды ===§r");
            sender.sendMessage("§e/vcon start§r - Запустить появление векса");
            sender.sendMessage("§e/vcon dovamp <ник>§r - Сделать игрока вампиром");
            sender.sendMessage("§e/vcon notvamp <ник>§r - Снять вампиризм");
            sender.sendMessage("§e/vcon adddays <ник> <дни>§r - Добавить дни вампиру");
            sender.sendMessage("§e/vcon removedays <ник> <дни>§r - Убрать дни вампира");
            sender.sendMessage("§e/vcon craft§r - Открыть гайд по крафтам");
            return true;
        }

        // ===== /vcon craft =====
        if (args[0].equalsIgnoreCase("craft")) {
            sender.sendMessage("§aГайд по крафтам Vcon:");
            sender.sendMessage("§bhttps://docs.google.com/document/d/1Ov5KBWAP2HZ0aJXrwIqkCuNybmVm9XATzmUsfopXTAI/edit?usp=sharing");
            return true;
        }

        // ===== /vcon start =====
        if (args[0].equalsIgnoreCase("start")) {
            if (!sender.isOp()) {
                sender.sendMessage("§cТолько для админов!");
                return true;
            }
            List<Player> players = new ArrayList<>(getServer().getOnlinePlayers());
            if (players.isEmpty()) {
                sender.sendMessage("§cНет игроков на сервере!");
                return true;
            }
            Player target = players.get(new Random().nextInt(players.size()));
            spawnVexNear(target);
            sender.sendMessage("§aВредина появилась рядом с " + target.getName() + "!");
            return true;
        }

        // ===== /vcon dovamp =====
        if (args[0].equalsIgnoreCase("dovamp")) {
            if (!sender.isOp()) {
                sender.sendMessage("§cТолько для админов!");
                return true;
            }
            if (args.length < 2) {
                sender.sendMessage("§cИспользуй: /vcon dovamp <ник>");
                return true;
            }
            Player target = getServer().getPlayer(args[1]);
            if (target == null) {
                sender.sendMessage("§cИгрок не найден!");
                return true;
            }
            vampireInfectionTime.put(target.getUniqueId(), System.currentTimeMillis());
            // target.sendMessage("§c§lТы стал вампиром!"); // УБРАНО
            sender.sendMessage("§aИгрок " + target.getName() + " теперь вампир!");
            return true;
        }

        // ===== /vcon notvamp =====
        if (args[0].equalsIgnoreCase("notvamp")) {
            if (!sender.isOp()) {
                sender.sendMessage("§cТолько для админов!");
                return true;
            }
            if (args.length < 2) {
                sender.sendMessage("§cИспользуй: /vcon notvamp <ник>");
                return true;
            }
            Player target = getServer().getPlayer(args[1]);
            if (target == null) {
                sender.sendMessage("§cИгрок не найден!");
                return true;
            }
            vampireInfectionTime.remove(target.getUniqueId());
            vampireDays.remove(target.getUniqueId());
            target.removePotionEffect(PotionEffectType.MINING_FATIGUE);
            target.removePotionEffect(PotionEffectType.REGENERATION);
            target.removePotionEffect(PotionEffectType.NIGHT_VISION);
            target.removePotionEffect(PotionEffectType.SPEED);
            target.removePotionEffect(PotionEffectType.JUMP_BOOST);
            target.setFireTicks(0);
            target.sendMessage("§a§lТы больше не вампир!");
            sender.sendMessage("§aУ игрока " + target.getName() + " убран вампиризм!");
            return true;
        }

        // ===== /vcon adddays =====
        if (args[0].equalsIgnoreCase("adddays")) {
            if (!sender.isOp()) {
                sender.sendMessage("§cТолько для админов!");
                return true;
            }
            if (args.length < 3) {
                sender.sendMessage("§cИспользуй: /vcon adddays <ник> <дни>");
                return true;
            }
            Player target = getServer().getPlayer(args[1]);
            if (target == null) {
                sender.sendMessage("§cИгрок не найден!");
                return true;
            }
            if (!vampireInfectionTime.containsKey(target.getUniqueId())) {
                sender.sendMessage("§cИгрок не вампир!");
                return true;
            }
            int days;
            try {
                days = Integer.parseInt(args[2]);
            } catch (NumberFormatException e) {
                sender.sendMessage("§cДни должны быть числом!");
                return true;
            }
            long currentTime = vampireInfectionTime.get(target.getUniqueId());
            long newTime = currentTime - (days * 1000L * 60 * 20);
            vampireInfectionTime.put(target.getUniqueId(), newTime);
            sender.sendMessage("§aДобавлено " + days + " дней игроку " + target.getName());
            return true;
        }

        // ===== /vcon removedays =====
        if (args[0].equalsIgnoreCase("removedays")) {
            if (!sender.isOp()) {
                sender.sendMessage("§cТолько для админов!");
                return true;
            }
            if (args.length < 3) {
                sender.sendMessage("§cИспользуй: /vcon removedays <ник> <дни>");
                return true;
            }
            Player target = getServer().getPlayer(args[1]);
            if (target == null) {
                sender.sendMessage("§cИгрок не найден!");
                return true;
            }
            if (!vampireInfectionTime.containsKey(target.getUniqueId())) {
                sender.sendMessage("§cИгрок не вампир!");
                return true;
            }
            int days;
            try {
                days = Integer.parseInt(args[2]);
            } catch (NumberFormatException e) {
                sender.sendMessage("§cДни должны быть числом!");
                return true;
            }
            long currentTime = vampireInfectionTime.get(target.getUniqueId());
            long newTime = currentTime + (days * 1000L * 60 * 20);
            vampireInfectionTime.put(target.getUniqueId(), newTime);
            sender.sendMessage("§aУбрано " + days + " дней у игрока " + target.getName());
            return true;
        }

        sender.sendMessage("§cНеизвестная команда. Используй /vcon help");
        return true;
    }

    // ===== СПАВН ВРЕДИНЫ =====
    private void spawnVexNear(Player player) {
        World world = player.getWorld();
        Location loc = player.getLocation().add(
                (new Random().nextInt(10) - 5),
                2,
                (new Random().nextInt(10) - 5)
        );
        loc.setY(Math.max(loc.getY(), world.getHighestBlockYAt(loc) + 1));

        Vex vex = world.spawn(loc, Vex.class);
        vex.setCustomName("§cСтранный векс");
        vex.setCustomNameVisible(true);
        vex.setTarget(player);

        for (Player p : getServer().getOnlinePlayers()) {
            p.playSound(p.getLocation(), Sound.ENTITY_CHICKEN_AMBIENT, 1.0f, 1.0f);
            p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 1.0f, 1.0f);
        }
    }

    // ===== УКУС =====
    @EventHandler
    public void onVexAttack(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Vex vex)) return;
        if (!(event.getEntity() instanceof Player player)) return;
        if (vex.getCustomName() == null || !vex.getCustomName().contains("Странный векс")) return;

        vampireInfectionTime.put(player.getUniqueId(), System.currentTimeMillis());
        player.sendMessage("§c§lТы был укушен! Ты теперь вампир!");
        vex.setHealth(0);
    }

    // ===== НАСЫЩЕНИЕ =====
    @EventHandler
    public void onVampireKill(EntityDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        if (killer == null) return;
        if (!vampireInfectionTime.containsKey(killer.getUniqueId())) return;

        Entity victim = event.getEntity();
        int foodToAdd = 0;
        if (victim instanceof Animals) foodToAdd = 4;
        else if (victim instanceof Villager) foodToAdd = 10;
        else if (victim instanceof Player) foodToAdd = 20;

        if (foodToAdd > 0) {
            int newFood = killer.getFoodLevel() + foodToAdd;
            if (newFood > 20) newFood = 20;
            killer.setFoodLevel(newFood);
        }
    }

    // ===== ЗАПРЕТ ЕДЫ =====
    @EventHandler
    public void onVampireEat(PlayerItemConsumeEvent event) {
        Player player = event.getPlayer();
        if (!vampireInfectionTime.containsKey(player.getUniqueId())) return;
        event.setCancelled(true);
        player.sendMessage("§cТы вампир! Ты не можешь есть еду!");
    }
}