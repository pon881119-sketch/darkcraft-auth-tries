package ru.darkcraft.authtries;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class AuthTries extends JavaPlugin {

    private static final int MAX_TRIES = 3;
    private static final long RESET_MS = 10 * 60 * 1000L;

    private final Map<UUID, Integer> fails = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastFail = new ConcurrentHashMap<>();

    @Override
    @SuppressWarnings("unchecked")
    public void onEnable() {
        Plugin authMe = Bukkit.getPluginManager().getPlugin("AuthMe");
        if (authMe == null) {
            getLogger().severe("AuthMe не найден, плагин выключается.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        ClassLoader cl = authMe.getClass().getClassLoader();
        try {
            Class<? extends Event> failed =
                    (Class<? extends Event>) Class.forName("fr.xephi.authme.events.FailedLoginEvent", true, cl);
            Bukkit.getPluginManager().registerEvent(failed, new org.bukkit.event.Listener() {},
                    EventPriority.NORMAL, (listener, event) -> onFail(event), this);

            Class<? extends Event> login =
                    (Class<? extends Event>) Class.forName("fr.xephi.authme.events.LoginEvent", true, cl);
            Bukkit.getPluginManager().registerEvent(login, new org.bukkit.event.Listener() {},
                    EventPriority.NORMAL, (listener, event) -> onLogin(event), this);

            getLogger().info("AuthTries включён: " + MAX_TRIES + " попытки на пароль.");
        } catch (ClassNotFoundException e) {
            getLogger().severe("Не найден класс события AuthMe: " + e.getMessage());
            Bukkit.getPluginManager().disablePlugin(this);
        }
    }

    private Player getPlayer(Event event) {
        try {
            return (Player) event.getClass().getMethod("getPlayer").invoke(event);
        } catch (Throwable t) {
            getLogger().warning("Не удалось получить игрока из события: " + t);
            return null;
        }
    }

    private void onFail(Event event) {
        Player p = getPlayer(event);
        if (p == null) return;
        UUID id = p.getUniqueId();
        long now = System.currentTimeMillis();

        Long last = lastFail.get(id);
        if (last != null && now - last > RESET_MS) {
            fails.remove(id);
        }
        lastFail.put(id, now);
        int count = fails.merge(id, 1, Integer::sum);

        Bukkit.getScheduler().runTask(this, () -> {
            if (!p.isOnline()) return;
            if (count >= MAX_TRIES) {
                fails.remove(id);
                lastFail.remove(id);
                p.kickPlayer(ChatColor.translateAlternateColorCodes('&',
                        "&cСлишком много неверных паролей (" + MAX_TRIES + "/" + MAX_TRIES + ").\n&7Зайди снова и попробуй ещё раз."));
            } else {
                p.sendMessage(ChatColor.translateAlternateColorCodes('&',
                        "&eПопытка &c" + count + "/" + MAX_TRIES + " &7— осталось " + (MAX_TRIES - count)));
            }
        });
    }

    private void onLogin(Event event) {
        Player p = getPlayer(event);
        if (p == null) return;
        fails.remove(p.getUniqueId());
        lastFail.remove(p.getUniqueId());
    }
}
