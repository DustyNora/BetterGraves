package com.dustynora.bettergraves.storage;

import java.io.IOException;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;
import com.dustynora.bettergraves.BetterGraves;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

/** Direct JDBC/Hikari persistence using the BetterGraves v1 grave schema. */
public final class GravesMySQLTable implements AutoCloseable {
 private final BetterGraves plugin;
 private final String tableName;
 private final HikariDataSource dataSource;

 public GravesMySQLTable(BetterGraves plugin,String tableName,ConfigurationSection database){
  this.plugin=plugin;
  if(tableName==null||!tableName.matches("[A-Za-z0-9_]+"))throw new IllegalArgumentException("Invalid table name");
  this.tableName=tableName;
  HikariConfig pool=new HikariConfig();
  String jdbcUrl=database.getString("JdbcUrl","");
  if(jdbcUrl.isBlank()){
   String host=database.getString("Host","localhost");int port=database.getInt("Port",3306);String schema=database.getString("Database","bettergraves");
   jdbcUrl="jdbc:mysql://"+host+":"+port+"/"+schema+"?useSSL="+database.getBoolean("UseSSL",false)+"&allowPublicKeyRetrieval=true&serverTimezone=UTC";
  }
  pool.setJdbcUrl(jdbcUrl);pool.setUsername(database.getString("Username","root"));pool.setPassword(database.getString("Password",""));pool.setPoolName("BetterGraves-MySQL");
  pool.setMaximumPoolSize(Math.max(1,database.getInt("Pool.MaximumPoolSize",database.getInt("MaxConnections",5))));
  pool.setMinimumIdle(Math.max(0,Math.min(pool.getMaximumPoolSize(),database.getInt("Pool.MinimumIdle",1))));
  pool.setConnectionTimeout(Math.max(1000L,database.getLong("Pool.ConnectionTimeout",10000L)));
  pool.setInitializationFailTimeout(Math.max(1000L,database.getLong("Pool.InitializationFailTimeout",10000L)));
  this.dataSource=new HikariDataSource(pool);initializeSchema();
 }

 private String q(String name){char tick=(char)96;return tick+name+tick;}
 private String createTableSql(){
  return "CREATE TABLE IF NOT EXISTS "+q(tableName)+" ("
   +q("id")+" BIGINT NOT NULL AUTO_INCREMENT,"+q("broken")+" TINYINT(1) NOT NULL,"+q("player_uuid")+" VARCHAR(36) NOT NULL,"
   +q("player_name")+" VARCHAR(64) NOT NULL,"+q("death_message")+" TEXT,"+q("time")+" BIGINT NOT NULL,"+q("exp")+" INT NOT NULL,"
   +q("main_hand_slot")+" INT NOT NULL DEFAULT -1,"
   +q("destroyed")+" TINYINT(1) NOT NULL,"+q("destroyed_time")+" BIGINT NOT NULL,"+q("world_uuid")+" VARCHAR(36) NOT NULL,"
   +q("x")+" INT NOT NULL,"+q("y")+" INT NOT NULL,"+q("z")+" INT NOT NULL,"+q("display_uuid")+" VARCHAR(36) NULL,"
   +q("head_display_uuid")+" VARCHAR(36) NULL,"+q("grave_display_type")+" VARCHAR(32) NULL,"+q("items_encoded")+" MEDIUMTEXT NOT NULL,"
   +"PRIMARY KEY ("+q("id")+"), INDEX "+q("idx_player_uuid")+" ("+q("player_uuid")+"), INDEX "+q("idx_broken")+" ("+q("broken")+"),"
   +"UNIQUE KEY "+q("uk_grave_identity")+" ("+q("player_uuid")+","+q("world_uuid")+","+q("x")+","+q("y")+","+q("z")+","+q("time")+")"
   +") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4";
 }
 private void initializeSchema(){
  try(Connection c=dataSource.getConnection();Statement s=c.createStatement()){
   s.execute(createTableSql());ensureColumn(c,"main_hand_slot","INT NOT NULL DEFAULT -1");ensureColumn(c,"display_uuid","VARCHAR(36) NULL");ensureColumn(c,"head_display_uuid","VARCHAR(36) NULL");ensureColumn(c,"grave_display_type","VARCHAR(32) NULL");ensureColumn(c,"items_encoded","MEDIUMTEXT NULL");
  }catch(SQLException e){close();throw new IllegalStateException("Could not initialize BetterGraves MySQL storage",e);}
 }
 private void ensureColumn(Connection c,String column,String definition)throws SQLException{
  DatabaseMetaData meta=c.getMetaData();try(ResultSet rs=meta.getColumns(c.getCatalog(),null,tableName,column)){if(rs.next())return;}
  try(Statement s=c.createStatement()){s.executeUpdate("ALTER TABLE "+q(tableName)+" ADD COLUMN "+q(column)+" "+definition);}
 }
 private boolean valid(GravesConfig g){return g!=null&&g.getUuid()!=null&&g.getLocation()!=null&&g.getLocation().getWorld()!=null;}
 private String identity(){return q("player_uuid")+"=? AND "+q("world_uuid")+"=? AND "+q("x")+"=? AND "+q("y")+"=? AND "+q("z")+"=? AND "+q("time")+"=?";}
 private void bindIdentity(PreparedStatement ps,int n,GravesConfig g)throws SQLException{ps.setString(n,g.getUuid().toString());ps.setString(n+1,g.getLocation().getWorld().getUID().toString());ps.setInt(n+2,g.getLocation().getBlockX());ps.setInt(n+3,g.getLocation().getBlockY());ps.setInt(n+4,g.getLocation().getBlockZ());ps.setLong(n+5,g.getTime());}
 private String safe(String s){return s==null?"":s;}private String uuid(UUID id){return id==null?null:id.toString();}
 private UUID parseUuid(String s){try{return s==null||s.isBlank()?null:UUID.fromString(s);}catch(IllegalArgumentException ignored){return null;}}
 private String encode(HashMap<Integer,ItemStack> items)throws SQLException{try{return InventorySerializer.encode(items);}catch(IOException|RuntimeException e){throw new SQLException("Inventory serialization failed; refusing to overwrite grave row",e);}}
 private HashMap<Integer,ItemStack> decode(String items){try{return InventorySerializer.decode(items);}catch(IOException e){throw new IllegalStateException("Unable to decode a stored grave inventory; startup aborted to protect the database row.",e);}}
 private void debug(Throwable e){plugin.debug(e);}

 public void upsertGrave(GravesConfig grave, boolean broken) {
  if (!valid(grave)) return;
  String sql = "INSERT INTO " + q(tableName)
    + " (broken,player_uuid,player_name,death_message,time,exp,main_hand_slot,destroyed,destroyed_time,world_uuid,x,y,z,display_uuid,head_display_uuid,grave_display_type,items_encoded)"
    + " VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?) ON DUPLICATE KEY UPDATE "
    + q("broken") + "=VALUES(" + q("broken") + "),"
    + q("player_name") + "=VALUES(" + q("player_name") + "),"
    + q("death_message") + "=VALUES(" + q("death_message") + "),"
    + q("exp") + "=VALUES(" + q("exp") + "),"
    + q("main_hand_slot") + "=VALUES(" + q("main_hand_slot") + "),"
    + q("destroyed") + "=VALUES(" + q("destroyed") + "),"
    + q("destroyed_time") + "=VALUES(" + q("destroyed_time") + "),"
    + q("display_uuid") + "=VALUES(" + q("display_uuid") + "),"
    + q("head_display_uuid") + "=VALUES(" + q("head_display_uuid") + "),"
    + q("grave_display_type") + "=VALUES(" + q("grave_display_type") + "),"
    + q("items_encoded") + "=VALUES(" + q("items_encoded") + ")";
  try (Connection connection = dataSource.getConnection(); PreparedStatement statement = connection.prepareStatement(sql)) {
   bindInsert(statement, grave, broken);
   statement.executeUpdate();
  } catch (SQLException error) {
   debug(error);
  }
 }

 public void updateExistingGrave(GravesConfig grave, boolean broken) {
  if (!valid(grave)) return;
  String sql = "UPDATE " + q(tableName) + " SET "
    + q("broken") + "=?," + q("player_name") + "=?," + q("death_message") + "=?,"
    + q("exp") + "=?," + q("main_hand_slot") + "=?," + q("destroyed") + "=?,"
    + q("destroyed_time") + "=?," + q("display_uuid") + "=?," + q("head_display_uuid") + "=?,"
    + q("grave_display_type") + "=?," + q("items_encoded") + "=? WHERE " + identity();
  try (Connection connection = dataSource.getConnection(); PreparedStatement statement = connection.prepareStatement(sql)) {
   statement.setInt(1, broken ? 1 : 0);
   statement.setString(2, safe(grave.getPlayerName()));
   statement.setString(3, safe(grave.getDeathMessage()));
   statement.setInt(4, grave.getExp());
   statement.setInt(5, grave.getMainHandSlot());
   statement.setInt(6, grave.isDestroyed() ? 1 : 0);
   statement.setLong(7, grave.getDestroyedTime());
   statement.setString(8, uuid(grave.getDisplayUUID()));
   statement.setString(9, uuid(grave.getHeadDisplayUUID()));
   statement.setString(10, safe(grave.getGraveDisplayType()));
   statement.setString(11, encode(grave.getItems()));
   bindIdentity(statement, 12, grave);
   statement.executeUpdate();
  } catch (SQLException error) {
   debug(error);
  }
 }

 public void setBroken(GravesConfig grave, boolean broken) {
  if (!valid(grave)) return;
  String sql = "UPDATE " + q(tableName) + " SET " + q("broken") + "=? WHERE " + identity();
  try (Connection connection = dataSource.getConnection(); PreparedStatement statement = connection.prepareStatement(sql)) {
   statement.setInt(1, broken ? 1 : 0);
   bindIdentity(statement, 2, grave);
   statement.executeUpdate();
  } catch (SQLException error) {
   debug(error);
  }
 }

 public void deleteGrave(GravesConfig grave) {
  if (!valid(grave)) return;
  String sql = "DELETE FROM " + q(tableName) + " WHERE " + identity();
  try (Connection connection = dataSource.getConnection(); PreparedStatement statement = connection.prepareStatement(sql)) {
   bindIdentity(statement, 1, grave);
   statement.executeUpdate();
  } catch (SQLException error) {
   debug(error);
  }
 }

 public List<GravesConfig> loadAll(boolean broken) {
  List<GravesConfig> records = new ArrayList<>();
  String sql = "SELECT * FROM " + q(tableName) + " WHERE " + q("broken") + "=?";
  try (Connection connection = dataSource.getConnection(); PreparedStatement statement = connection.prepareStatement(sql)) {
   statement.setInt(1, broken ? 1 : 0);
   try (ResultSet results = statement.executeQuery()) {
    while (results.next()) {
     UUID owner = parseUuid(results.getString("player_uuid"));
     UUID worldId = parseUuid(results.getString("world_uuid"));
     if (owner == null || worldId == null) continue;
     World world = Bukkit.getWorld(worldId);
     Location location = new Location(world, results.getInt("x"), results.getInt("y"), results.getInt("z"));
     GravesConfig record = new GravesConfig(owner, safe(results.getString("player_name")), location,
       decode(results.getString("items_encoded")), results.getInt("exp"), safe(results.getString("death_message")),
       results.getLong("time"), results.getInt("destroyed") != 0, results.getLong("destroyed_time"),
       parseUuid(results.getString("display_uuid")), parseUuid(results.getString("head_display_uuid")),
       results.getString("grave_display_type"));
     record.setWorldUuid(worldId);
     record.setMainHandSlot(results.getInt("main_hand_slot"));
     records.add(record);
    }
   }
  } catch (SQLException error) {
   throw new IllegalStateException("Could not load grave records; startup aborted to protect persisted data.", error);
  }
  return records;
 }

 private void bindInsert(PreparedStatement statement, GravesConfig grave, boolean broken) throws SQLException {
  statement.setInt(1, broken ? 1 : 0);
  statement.setString(2, grave.getUuid().toString());
  statement.setString(3, safe(grave.getPlayerName()));
  statement.setString(4, safe(grave.getDeathMessage()));
  statement.setLong(5, grave.getTime());
  statement.setInt(6, grave.getExp());
  statement.setInt(7, grave.getMainHandSlot());
  statement.setInt(8, grave.isDestroyed() ? 1 : 0);
  statement.setLong(9, grave.getDestroyedTime());
  statement.setString(10, grave.getLocation().getWorld().getUID().toString());
  statement.setInt(11, grave.getLocation().getBlockX());
  statement.setInt(12, grave.getLocation().getBlockY());
  statement.setInt(13, grave.getLocation().getBlockZ());
  statement.setString(14, uuid(grave.getDisplayUUID()));
  statement.setString(15, uuid(grave.getHeadDisplayUUID()));
  statement.setString(16, safe(grave.getGraveDisplayType()));
  statement.setString(17, encode(grave.getItems()));
 }
 @Override public void close(){dataSource.close();}
}
