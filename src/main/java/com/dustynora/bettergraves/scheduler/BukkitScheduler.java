package com.dustynora.bettergraves.scheduler;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import com.tcoded.folialib.FoliaLib;

/** Region-aware scheduling facade with an owned timer for delayed dispatch. */
public final class BukkitScheduler {
    private final FoliaLib folia;
    private final ScheduledExecutorService timer;
    public BukkitScheduler(JavaPlugin plugin) {
        folia = new FoliaLib(plugin);
        ThreadFactory factory = task -> { Thread thread = new Thread(task,"BetterGraves-Timer"); thread.setDaemon(true); return thread; };
        timer = Executors.newSingleThreadScheduledExecutor(factory);
    }
    public void runTask(JavaPlugin plugin,Runnable task) { folia.getScheduler().runNextTick(ignored -> task.run()); }
    public void runTask(JavaPlugin plugin,Runnable task,Location location) { if(location==null) runTask(plugin,task); else folia.getScheduler().runAtLocation(location,ignored -> task.run()); }
    public void runTaskLater(JavaPlugin plugin,Runnable task,long ticks) { timer.schedule(() -> runTask(plugin,task),Math.max(0,ticks)*50L,TimeUnit.MILLISECONDS); }
    public void runTaskLater(JavaPlugin plugin,Runnable task,long ticks,Location location) { timer.schedule(() -> runTask(plugin,task,location),Math.max(0,ticks)*50L,TimeUnit.MILLISECONDS); }
    public void runTaskAsynchronously(JavaPlugin plugin,Runnable task) { folia.getScheduler().runAsync(ignored -> task.run()); }
    public void runTaskLaterAsynchronously(JavaPlugin plugin,Runnable task,long ticks) { timer.schedule(() -> runTaskAsynchronously(plugin,task),Math.max(0,ticks)*50L,TimeUnit.MILLISECONDS); }
    public ScheduledFuture<?> runTaskTimer(JavaPlugin plugin,Runnable task,long delay,long period) { return timer.scheduleAtFixedRate(() -> runTask(plugin,task),Math.max(0,delay)*50L,Math.max(1,period)*50L,TimeUnit.MILLISECONDS); }
    public void runTask(JavaPlugin plugin,Runnable task,Entity entity) { folia.getScheduler().runAtEntity(entity,ignored -> task.run()); }
    public void runTaskLater(JavaPlugin plugin,Runnable task,long ticks,Entity entity) { folia.getScheduler().runAtEntityLater(entity,task,Math.max(0,ticks)); }
    public Player getPlayer(java.util.UUID uuid) { return folia.getScheduler().getPlayer(uuid); }
    public java.util.concurrent.CompletableFuture<Boolean> teleportAsync(Entity entity,Location location) { return folia.getScheduler().teleportAsync(entity,location); }
    public ScheduledExecutorService getTimer() { return timer; }
    public boolean isOwnedByCurrentRegion(Location location) { return folia.getScheduler().isOwnedByCurrentRegion(location); }
    public boolean isGlobalTickThread() { return folia.getScheduler().isGlobalTickThread(); }
    public boolean isFolia() { return folia.isFolia(); }
    public void shutdown() { timer.shutdownNow(); folia.getScheduler().cancelAllTasks(); }
}
