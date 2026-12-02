package com.dustynora.bettergraves;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.configuration.serialization.ConfigurationSerialization;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

import com.dustynora.bettergraves.breaking.PlayerBreakManager;
import com.dustynora.bettergraves.commands.CommandHandler;
import com.dustynora.bettergraves.commands.CommandLoader;
import com.dustynora.bettergraves.commands.executor.CommandBetterGraves;
import com.dustynora.bettergraves.commands.tabcomplete.BetterGravesTabCompleter;
import com.dustynora.bettergraves.config.Config;
import com.dustynora.bettergraves.events.GraveRemoveReason;
import com.dustynora.bettergraves.graves.Grave;
import com.dustynora.bettergraves.graves.GraveDisplayEntityHandle;
import com.dustynora.bettergraves.graves.MarkerRecoveryStatus;
import com.dustynora.bettergraves.listeners.GraveBlockProtectionListener;
import com.dustynora.bettergraves.listeners.GraveClaimListener;
import com.dustynora.bettergraves.listeners.PlayerDeathListener;
import com.dustynora.bettergraves.listeners.RecoveryCompassListener;
import com.dustynora.bettergraves.nbt.NBTConfigManager;
import com.dustynora.bettergraves.pluginhandles.PvpManagerHandle;
import com.dustynora.bettergraves.pluginhandles.SlimefunHandle;
import com.dustynora.bettergraves.scheduler.BukkitScheduler;
import com.dustynora.bettergraves.storage.GraveLocations;
import com.dustynora.bettergraves.storage.GraveStorageManager;
import com.dustynora.bettergraves.storage.GravesConfig;
import com.dustynora.bettergraves.ui.BInventoryListener;
import com.dustynora.bettergraves.util.ParsedDuration;
import com.dustynora.bettergraves.util.MiscUtils;
import lombok.Getter;

/** Bukkit-native BetterGraves plugin entry point. */
public final class BetterGraves extends JavaPlugin implements Listener {
 static {
  ConfigurationSerialization.registerClass(GravesConfig.class);
 }
 @Getter private final ArrayList<CommandHandler> commands = new ArrayList<>();
 /** Stable key for BetterGraves-owned world markers. */
 @Getter private final NamespacedKey key = new NamespacedKey("bettergraves", "grave_markers");
 @Getter private CommandLoader commandLoader;
 private List<Grave> graves = Collections.synchronizedList(new ArrayList<>());
 private List<Grave> brokenGraves = Collections.synchronizedList(new ArrayList<>());
 @Getter private ScheduledFuture<?> graveAuditTask;
 @Getter private GraveStorageManager storageManager;
 @Getter public static BetterGraves plugin;
 @Getter private GraveDisplayEntityHandle graveDisplayEntityHandler;
 @Getter private NBTConfigManager nbtConfigManager;
 @Getter private boolean nbtAPIHooked;
 @Getter private PlayerBreakManager playerBreakManager;
 @Getter private PvpManagerHandle pvpManager;
 @Getter private SlimefunHandle slimefun;
 @Getter private Config configFile;
 @Getter private GraveLocations gravesConfig;
 @Getter private BukkitScheduler bukkitScheduler;

 @Override public void onEnable() {
  plugin=this;
  bukkitScheduler=new BukkitScheduler(this);
  configFile=new Config(this);
  configFile.reloadData();
  gravesConfig=new GraveLocations(this);
  nbtConfigManager=new NBTConfigManager(this);
  initializePlugin();
 }

 private void initializePlugin() {
  graveDisplayEntityHandler=new GraveDisplayEntityHandle(this);
  storageManager=new GraveStorageManager(this);
  try {
   storageManager.init();
  } catch (RuntimeException error) {
   getLogger().log(Level.SEVERE,"Grave storage could not be opened. BetterGraves is disabling to avoid starting with an empty grave registry.",error);
   getServer().getPluginManager().disablePlugin(this);
   return;
  }
  getBukkitScheduler().runTask(this,()->{
   try { loadStoredGraves(); }
   catch (RuntimeException error) {
    getLogger().log(Level.SEVERE,"Grave records could not be loaded. BetterGraves is disabling without rewriting the source data.",error);
    getServer().getPluginManager().disablePlugin(this);
   }
  });

  commandLoader=new CommandLoader(this);
  commandLoader.loadCommands();
  registerCommandPermissions();
  playerBreakManager=new PlayerBreakManager(this);
  playerBreakManager.start();
  Bukkit.getPluginManager().registerEvents(new PlayerDeathListener(this),this);
  Bukkit.getPluginManager().registerEvents(new RecoveryCompassListener(this),this);
  Bukkit.getPluginManager().registerEvents(new GraveClaimListener(this),this);
  Bukkit.getPluginManager().registerEvents(new GraveBlockProtectionListener(this),this);
  Bukkit.getPluginManager().registerEvents(new BInventoryListener(),this);
  Bukkit.getPluginManager().registerEvents(this,this);

  CommandBetterGraves executor=new CommandBetterGraves(this);
  BetterGravesTabCompleter tab=new BetterGravesTabCompleter(this);
  registerCommand("graves",executor,tab);

  for(String name:new String[]{"BetterGraves.BreakOtherGraves"}){
   Permission permission=Bukkit.getPluginManager().getPermission(name);
   if(permission!=null)permission.setDefault(configFile.isGiveBreakOtherGravesPermission()?PermissionDefault.TRUE:PermissionDefault.OP);
  }
  if(Bukkit.getPluginManager().isPluginEnabled("PvPManager"))pvpManager=new PvpManagerHandle(this);
  if(Bukkit.getPluginManager().isPluginEnabled("Slimefun"))slimefun=new SlimefunHandle(this);
  nbtAPIHooked=Bukkit.getPluginManager().isPluginEnabled("NBTAPI");
  getLogger().info("BetterGraves enabled using the Bukkit/Paper API.");

  graveAuditTask=getBukkitScheduler().getTimer().scheduleAtFixedRate(this::auditGraves,10,5,TimeUnit.SECONDS);
 }

 private void registerCommandPermissions(){
  for(CommandHandler handler:commands){
   for(String raw:handler.getPerm().split("\\|")){
    String name=raw.trim();
    if(name.isBlank()||Bukkit.getPluginManager().getPermission(name)!=null)continue;
    try{Bukkit.getPluginManager().addPermission(new Permission(name,PermissionDefault.OP));}
    catch(IllegalArgumentException alreadyRegistered){getLogger().fine("Permission already registered: "+name);}
   }
  }
 }

 private void registerCommand(String name,CommandBetterGraves executor,BetterGravesTabCompleter tab){
  PluginCommand command=getCommand(name);
  if(command==null){getLogger().severe("Command '"+name+"' is missing from plugin.yml");return;}
  command.setExecutor(executor);command.setTabCompleter(tab);
 }

 private void loadStoredGraves(){
  List<GravesConfig> storedBroken=storageManager.loadBrokenGraves();
  List<GravesConfig> stored=storageManager.loadGraves();
  int brokenCount=storedBroken==null?0:storedBroken.size();
  int activeCount=stored==null?0:stored.size();
  AtomicInteger pending=new AtomicInteger(brokenCount+activeCount);
  if(pending.get()==0){finishStartupLoad();return;}
  if(storedBroken!=null)for(GravesConfig record:storedBroken){
   if(record==null||record.getLocation()==null||record.getLocation().getWorld()==null){completeStartupRecord(pending);continue;}
   getBukkitScheduler().runTask(this,()->{
    try{loadBrokenRecord(record);}catch(Throwable error){getLogger().log(Level.SEVERE,"Unable to initialize a broken grave; retaining its record.",error);synchronized(brokenGraves){brokenGraves.add(new Grave(this,record));}}
    finally{completeStartupRecord(pending);}
   },record.getLocation());
  }
  if(stored!=null)for(GravesConfig record:stored){
   if(record==null||record.getLocation()==null||record.getLocation().getWorld()==null){completeStartupRecord(pending);continue;}
   getBukkitScheduler().runTask(this,()->{
    try{loadActiveRecord(record);}catch(Throwable error){getLogger().log(Level.SEVERE,"Unable to initialize a grave; retaining its record.",error);synchronized(graves){graves.add(new Grave(this,record));}}
    finally{completeStartupRecord(pending);}
   },record.getLocation());
  }
 }

 private void completeStartupRecord(AtomicInteger pending){
  if(pending.decrementAndGet()==0)getBukkitScheduler().runTask(this,this::finishStartupLoad);
 }

 private void loadBrokenRecord(GravesConfig record){
  Grave grave=new Grave(this,record);
  if(containsByKey(brokenGraves,grave))return;
  try{grave.loadChunk(false);}catch(Exception error){getLogger().log(Level.WARNING,"Unable to load broken-grave chunk",error);}
  grave.removeHologramsAround();
  record.setDestroyed(true);
  long destroyedTime=record.getDestroyedTime();
  if(destroyedTime==0){record.setDestroyedTime(System.currentTimeMillis());synchronized(brokenGraves){brokenGraves.add(grave);}return;}
  String rawLimit=configFile.getBrokenGraveTimeLimit();
  if(rawLimit==null||rawLimit.isBlank()){synchronized(brokenGraves){brokenGraves.add(grave);}return;}
  ParsedDuration limit=ParsedDuration.parse(rawLimit);
  if(limit.getMillis()<=0||System.currentTimeMillis()-destroyedTime<=limit.getMillis())synchronized(brokenGraves){brokenGraves.add(grave);}
 }

 private void loadActiveRecord(GravesConfig record){
  Grave grave=new Grave(this,record);
  if(containsByKey(graves,grave))return;
  try{grave.loadChunk(false);}catch(Exception error){getLogger().log(Level.WARNING,"Unable to load grave chunk",error);}
  grave.removeHologramsAround();
  MarkerRecoveryStatus status=grave.inspectAndRecoverMarker();
  if(status==MarkerRecoveryStatus.BLOCKED){synchronized(graves){graves.add(grave);}grave.checkTimeLimit(configFile.getGraveTimeLimit());getLogger().warning("Grave marker obstructed at "+record.getLocation()+"; stored items retained.");return;}
  if(status==MarkerRecoveryStatus.INACTIVE){synchronized(brokenGraves){if(!containsByKey(brokenGraves,grave))brokenGraves.add(grave);}storageManager.setBroken(record,true);return;}
  if(status==MarkerRecoveryStatus.PRESENT){grave.loadBlockMeta(record.getLocation().getBlock());grave.checkBlockDisplayAndFixIfMissing();}
  grave.createHologram();synchronized(graves){graves.add(grave);}grave.checkTimeLimit(configFile.getGraveTimeLimit());
 }

 private void finishStartupLoad(){
  gravesConfig.setBrokenGraves(brokenGraves);
  if(!storageManager.isMySQL()){
   storageManager.saveBrokenGravesFromObjects(brokenGraves);
   storageManager.saveGravesFromObjects(graves);
  }
  getLogger().info("Loaded "+graves.size()+" active and "+brokenGraves.size()+" recoverable graves.");
 }

 @EventHandler
 public void onWorldLoad(WorldLoadEvent event){
  if(!isEnabled()||storageManager==null)return;
  getBukkitScheduler().runTask(this,this::loadStoredGraves);
 }

 private void auditGraves(){
  if(plugin==null||!isEnabled()||graves==null)return;
  List<Grave> snapshot; synchronized(graves){snapshot=new ArrayList<>(graves);}
  for(Grave grave:snapshot){if(grave==null||grave.isRemove())continue;getBukkitScheduler().runTask(this,()->{
   if(grave.isRemove())return;
   MarkerRecoveryStatus status=grave.inspectAndRecoverMarker();
   if(status==MarkerRecoveryStatus.PRESENT){grave.loadBlockMeta(grave.getGravesConfig().getLocation().getBlock());grave.checkBlockDisplayAndFixIfMissing();}
   grave.checkGlowing();
  },grave.getGravesConfig().getLocation());}
 }

 public void addGrave(Grave grave){if(grave==null||grave.getGravesConfig()==null)return;if(!containsByKey(graves,grave))graves.add(grave);if(storageManager.isMySQL())storageManager.upsertGrave(grave.getGravesConfig(),false);else storageManager.saveGravesFromObjects(graves);}
 public void removeGrave(Grave grave){removeGrave(grave,GraveRemoveReason.MANUAL_REMOVE);}
 public void removeGrave(Grave grave,GraveRemoveReason reason){
  if(grave==null||grave.getGravesConfig()==null)return;
  removeFromListByKey(graves,grave);
  boolean discardRecord=reason==GraveRemoveReason.CLAIMED||(reason==GraveRemoveReason.LIMIT_REACHED&&configFile.isDropItemsOnGraveRemoval());
  removeFromListByKey(brokenGraves,grave);
  if(!discardRecord&&!containsByKey(brokenGraves,grave))brokenGraves.add(grave);
  if(storageManager.isMySQL()){
   if(discardRecord)storageManager.deleteGrave(grave.getGravesConfig());
   else storageManager.updateExistingGrave(grave.getGravesConfig(),true);
  }else{
   storageManager.saveBrokenGravesFromObjects(brokenGraves);
   storageManager.saveGravesFromObjects(graves);
  }
 }
 public void recreateBrokenGrave(Grave grave){
  if(grave==null||grave.getGravesConfig()==null)return;
  if(!getBukkitScheduler().isOwnedByCurrentRegion(grave.getGravesConfig().getLocation())){
   getBukkitScheduler().runTask(this,()->recreateBrokenGrave(grave),grave.getGravesConfig().getLocation());
   return;
  }
  if(!grave.isRemove()&&!grave.getGravesConfig().isDestroyed())return;
  if(!grave.canRecreateMarker()){
   getLogger().warning("Cannot restore grave at "+grave.getGravesConfig().getLocation()+": another solid block occupies the location; inventory record retained.");
   return;
  }
  grave.createBrokenGrave();
  synchronized(graves){if(!containsByKey(graves,grave))graves.add(grave);}
  removeFromListByKey(brokenGraves,grave);
  if(storageManager.isMySQL())storageManager.setBroken(grave.getGravesConfig(),false);
  else{storageManager.saveBrokenGravesFromObjects(brokenGraves);storageManager.saveGravesFromObjects(graves);}
 }
 private boolean containsByKey(List<Grave> list,Grave grave){if(list==null||grave==null||grave.getGravesConfig()==null||grave.getGravesConfig().getLocation()==null||grave.getGravesConfig().getLocation().getWorld()==null)return false;String key=buildGraveKey(grave);synchronized(list){for(Grave item:list)if(item!=null&&item.getGravesConfig()!=null&&key.equals(buildGraveKey(item)))return true;}return false;}
 private void removeFromListByKey(List<Grave> list,Grave grave){if(list==null||grave==null||grave.getGravesConfig()==null||grave.getGravesConfig().getLocation()==null||grave.getGravesConfig().getLocation().getWorld()==null)return;String key=buildGraveKey(grave);synchronized(list){list.removeIf(item->item!=null&&item.getGravesConfig()!=null&&key.equals(buildGraveKey(item)));}}
 private String buildGraveKey(Grave grave){GravesConfig c=grave.getGravesConfig();return c.getUuid()+"|"+c.getLocation().getWorld().getUID()+"|"+c.getLocation().getBlockX()+","+c.getLocation().getBlockY()+","+c.getLocation().getBlockZ()+"|"+c.getTime();}
 public void callEventSync(Event event){if(event!=null)Bukkit.getPluginManager().callEvent(event);}
 @Override public void onDisable(){if(graveAuditTask!=null)graveAuditTask.cancel(false);if(playerBreakManager!=null)playerBreakManager.stop();if(storageManager!=null){if(!storageManager.isMySQL()){storageManager.saveBrokenGravesFromObjects(brokenGraves);storageManager.saveGravesFromObjects(graves);}storageManager.close();}if(graves!=null)synchronized(graves){for(Grave grave:graves){grave.removeTimer();}}if(bukkitScheduler!=null)bukkitScheduler.shutdown();plugin=null;}
 public void reload(){configFile.reloadData();gravesConfig.reloadData();nbtConfigManager.reloadConfig();}
 public java.util.concurrent.ScheduledExecutorService getTimer(){return bukkitScheduler.getTimer();}
 public void debug(String message){if(configFile!=null&&"DEBUG".equalsIgnoreCase(configFile.getDebugLevel()))getLogger().info("[debug] "+message);}
 public void debug(Throwable error){if(configFile!=null&&"DEBUG".equalsIgnoreCase(configFile.getDebugLevel()))getLogger().log(Level.WARNING,"[debug]",error);}
 public List<Grave> getGraves(){synchronized(graves){return new ArrayList<>(graves);}}
 public List<Grave> getBrokenGraves(){synchronized(brokenGraves){return new ArrayList<>(brokenGraves);}}
 public int numberOfGraves(UUID uuid){synchronized(graves){return (int)graves.stream().filter(g->g.getGravesConfig().getUuid().equals(uuid)).count();}}
 public Grave getOldestGrave(UUID uuid){synchronized(graves){return graves.stream().filter(g->g.getGravesConfig().getUuid().equals(uuid)).min((a,b)->Long.compare(a.getGravesConfig().getTime(),b.getGravesConfig().getTime())).orElse(null);}}
 public List<Grave> getGraves(Player player){return getGraves(player.getUniqueId());}
 public List<Grave> getBrokenGraves(Player player){return getBrokenGraves(player.getUniqueId());}
 public List<Grave> getGraves(String player){synchronized(graves){return graves.stream().filter(g->g.isOwner(player)).toList();}}
 public List<Grave> getGraves(UUID owner){synchronized(graves){return graves.stream().filter(g->g.getGravesConfig().getUuid().equals(owner)).toList();}}
 public List<Grave> getBrokenGraves(UUID owner){synchronized(brokenGraves){return brokenGraves.stream().filter(g->g.getGravesConfig().getUuid().equals(owner)).toList();}}
 public Grave getLatestGrave(Player player){return getGraves(player).stream().max((a,b)->Long.compare(a.getGravesConfig().getTime(),b.getGravesConfig().getTime())).orElse(null);}
 public Grave getLatestGrave(UUID owner){return getGraves(owner).stream().max((a,b)->Long.compare(a.getGravesConfig().getTime(),b.getGravesConfig().getTime())).orElse(null);}
}

