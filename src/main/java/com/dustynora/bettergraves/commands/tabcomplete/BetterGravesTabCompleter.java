package com.dustynora.bettergraves.commands.tabcomplete;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import com.dustynora.bettergraves.BetterGraves;
import com.dustynora.bettergraves.commands.CommandHandler;

/** Bukkit-native subcommand and online-player tab completion. */
public final class BetterGravesTabCompleter implements TabCompleter {
 private final BetterGraves plugin;
 public BetterGravesTabCompleter(BetterGraves plugin){this.plugin=plugin;}
 @Override public List<String> onTabComplete(CommandSender sender,Command command,String alias,String[] args){
  String prefix=args.length==0?"":args[args.length-1];List<String> options=new ArrayList<>();
  if(args.length==1){for(CommandHandler handler:plugin.getCommands()){String[] pattern=handler.getArgs();if(pattern.length>0&&!pattern[0].startsWith("(")&&handler.hasPerm(sender))options.add(pattern[0]);}}
  else{for(CommandHandler handler:plugin.getCommands()){String[] pattern=handler.getArgs();if(pattern.length<args.length||!handler.hasPerm(sender))continue;boolean matches=true;for(int i=0;i<args.length-1;i++)if(!pattern[i].startsWith("(")&&!pattern[i].equalsIgnoreCase(args[i])){matches=false;break;}if(matches&&pattern[args.length-1].matches("(?i)\\(player\\)"))for(var player:Bukkit.getOnlinePlayers())options.add(player.getName());}}
  String lower=prefix.toLowerCase(Locale.ROOT);options.removeIf(value->!value.toLowerCase(Locale.ROOT).startsWith(lower));options.sort(String.CASE_INSENSITIVE_ORDER);return options.stream().distinct().toList();
 }
}
