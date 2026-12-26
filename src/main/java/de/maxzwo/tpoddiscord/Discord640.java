package de.maxzwo.tpoddiscord;
import java.util.*;import java.security.SecureRandom;import java.nio.file.*;import org.bukkit.*;import org.bukkit.entity.Player;import org.bukkit.event.*;import org.bukkit.event.player.*;import org.bukkit.configuration.file.YamlConfiguration;import org.bukkit.plugin.java.JavaPlugin;import org.bukkit.scheduler.BukkitTask;import net.kyori.adventure.text.event.*;
final class Discord640 {
 interface Bridge extends AutoCloseable{boolean ready();String linked(UUID id);void unlink(UUID id);void refresh(Map<UUID,String> ranks);default Set<UUID> linkedPlayers(){return Set.of();}void close();}
 record Code(UUID owner,long expires){}
 static final class Codes{
  final SecureRandom rng=new SecureRandom();final Map<String,Code> values=new HashMap<>();final Map<UUID,String> owners=new HashMap<>();
  synchronized String issue(UUID id,long now){clean(now);String old=owners.get(id);if(old!=null)return old;String alphabet="ABCDEFGHJKLMNPQRSTUVWXYZ23456789",code;do{StringBuilder b=new StringBuilder();for(int i=0;i<5;i++)b.append(alphabet.charAt(rng.nextInt(alphabet.length())));code=b.toString();}while(values.containsKey(code));values.put(code,new Code(id,now+30*60_000));owners.put(id,code);return code;}
  synchronized Code peek(String input,long now){clean(now);return values.get(input.toUpperCase(Locale.ROOT));}
  synchronized void remove(UUID id){String old=owners.remove(id);if(old!=null)values.remove(old);}
  synchronized void clean(long now){for(var e:new ArrayList<>(values.entrySet()))if(e.getValue().expires<=now)remove(e.getValue().owner);}
 }
 static final Codes codes=new Codes();static DiscordAddon plugin;static YamlConfiguration config;static volatile Bridge bridge;static BukkitTask timer;
 static final Map<UUID,String> rankCache=new java.util.concurrent.ConcurrentHashMap<>(),nameCache=new java.util.concurrent.ConcurrentHashMap<>();
 static String rank(String value){String t=value==null?"":value.toLowerCase(Locale.ROOT).replace("+","plus").replaceAll("[^a-z]","");return DiscordAddon.SMP_RANKS.contains(t)?t:"spieler";}
 static void tell(UUID id,String message){if(plugin==null||!plugin.isEnabled())return;Bukkit.getScheduler().runTask(plugin,()->{Player p=Bukkit.getPlayer(id);if(p!=null)p.sendMessage(Pets608.text(message));});}
 static void sendInvite(Player p){String url=DiscordAddon.SMP_INVITE;p.sendMessage(Pets608.text("&8► &eUnser Discord: &b"+url).clickEvent(ClickEvent.openUrl(url)));}
 static void execute(Player p,String[] a){if(a.length==0){sendInvite(p);return;}
  if(a.length!=1||!Set.of("verify","unverify").contains(a[0].toLowerCase(Locale.ROOT))){p.sendMessage(Pets608.text("&cBenutze: &7/discord <verify|unverify>"));return;}
  Bridge b=bridge;if(b==null||!b.ready()){p.sendMessage(Pets608.text("&cDie Discord-Verifizierung ist noch nicht eingerichtet oder der Bot ist nicht verbunden."));return;}
  UUID uid=p.getUniqueId();if(a[0].equalsIgnoreCase("unverify")){codes.remove(uid);b.unlink(uid);return;}if(b.linked(uid)!=null){p.sendMessage(Pets608.text("&aDu bist bereits auf unserem Discord verifiziert."));return;}
  try{rankCache.put(uid,plugin.smpRank(uid));nameCache.put(uid,p.getName());}catch(Exception ex){p.sendMessage(Pets608.text("&cDein Rang konnte gerade nicht ermittelt werden."));return;}
  String code=codes.issue(uid,System.currentTimeMillis());p.sendMessage(Pets608.text("\n &8► &eDu hast 30 Minuten Zeit, den Code im Channel &b#verifizierung &ezu schreiben.\n\n &8► &fDein Verifizierungs-Code: &3&l"+code).clickEvent(ClickEvent.copyToClipboard(code)).hoverEvent(HoverEvent.showText(Pets608.text("&b&oKlicke, um den Code zu kopieren."))));
 }
 static void install(DiscordAddon p,YamlConfiguration c){close();plugin=p;config=c;
  timer=Bukkit.getScheduler().runTaskTimer(p,()->{try{
   if(bridge==null&&p.enabled&&Bukkit.getPluginManager().isPluginEnabled("DiscordSRV")){p.smpRank(new UUID(0,0));bridge=new DiscordBridge640();}
   Bridge b=bridge;if(b!=null){for(Player player:Bukkit.getOnlinePlayers()){rankCache.put(player.getUniqueId(),p.smpRank(player.getUniqueId()));nameCache.put(player.getUniqueId(),player.getName());}for(UUID uid:b.linkedPlayers()){rankCache.put(uid,p.smpRank(uid));if(!nameCache.containsKey(uid)){String name=Bukkit.getOfflinePlayer(uid).getName();if(name!=null)nameCache.put(uid,name);}}DiscordCommunity644.capture();b.refresh(Map.copyOf(rankCache));}
   codes.clean(System.currentTimeMillis());
  }catch(Exception ex){p.warn("SMP Rang-/Verifizierungsabgleich pausiert: "+ex.getClass().getSimpleName());}},20,100);
 }
 static void close(){if(timer!=null)timer.cancel();timer=null;if(bridge!=null)bridge.close();bridge=null;config=null;codes.values.clear();codes.owners.clear();rankCache.clear();nameCache.clear();plugin=null;}
}
