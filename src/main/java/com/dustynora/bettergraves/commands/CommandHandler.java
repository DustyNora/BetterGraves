package com.dustynora.bettergraves.commands;
import java.util.ArrayList;import java.util.Arrays;import java.util.Locale;
import org.bukkit.ChatColor;import org.bukkit.command.CommandSender;import org.bukkit.entity.Player;import org.bukkit.plugin.java.JavaPlugin;import net.md_5.bungee.api.chat.TextComponent;import com.dustynora.bettergraves.util.MessageAPI;
/** Focused Bukkit command descriptor replacing the previous framework command class. */
public abstract class CommandHandler {
 private final JavaPlugin plugin;private final String[] args;private final String permission;private final String help;private final boolean allowConsole;
 protected CommandHandler(JavaPlugin plugin,String[] args,String permission,String help){this(plugin,args,permission,help,true);}
 protected CommandHandler(JavaPlugin plugin,String[] args,String permission,String help,boolean allowConsole){this.plugin=plugin;this.args=args.clone();this.permission=permission==null?"":permission;this.help=help==null?"":help;this.allowConsole=allowConsole;}
 public abstract void execute(CommandSender sender,String[] args);
 public boolean hasPerm(CommandSender sender){
  if(permission.isBlank())return true;
  for(String raw:permission.split("\\|")){
   String p=raw.trim();
   if(sender.hasPermission(p))return true;
  }
  return false;
 }
 public boolean runCommand(CommandSender sender,String[] input){if(input.length<args.length)return false;for(int i=0;i<args.length;i++){String pattern=args[i];String actual=input[i];if(pattern.startsWith("(")&&pattern.endsWith(")")){if(pattern.equalsIgnoreCase("(number)"))try{Integer.parseInt(actual);}catch(NumberFormatException e){return false;}continue;}if(!pattern.equalsIgnoreCase(actual))return false;}if(!(sender instanceof Player)&&!allowConsole){sendMessage(sender,"&cMust be a player to do this");return true;}if(!hasPerm(sender)){sendMessage(sender,"&cYou do not have permission");return true;}execute(sender,input);return true;}
 public String getPerm(){return permission;}
 public String[] getArgs(){return args.clone();}
 public String getHelpLineCommand(String root){return root+" "+String.join(" ",args).replaceAll("\\(([^)]+)\\)","<$1>");}
 public TextComponent getHelpLine(String root){return new TextComponent(getHelpLineCommand(root)+" - "+help);}
 public void sendMessage(CommandSender sender,String text){sender.sendMessage(MessageAPI.colorize(text));}
 public void sendMessage(CommandSender sender,ArrayList<String> lines){for(String line:lines)sendMessage(sender,line);}
 public void sendMessageJson(CommandSender sender,ArrayList<TextComponent> components){if(sender instanceof Player p){for(TextComponent component:components)p.spigot().sendMessage(component);}else for(TextComponent component:components)sender.sendMessage(ChatColor.stripColor(component.toLegacyText()));}
 public JavaPlugin getPlugin(){return plugin;}
}


