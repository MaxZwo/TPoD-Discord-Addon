package de.maxzwo.tpoddiscord;

import java.util.*;
import java.util.concurrent.*;
import java.nio.file.*;
import java.lang.reflect.Field;import java.lang.reflect.Method;
import org.bukkit.Bukkit;
import org.bukkit.command.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import github.scarsz.discordsrv.DiscordSRV;
import github.scarsz.discordsrv.dependencies.jda.api.JDA;
import github.scarsz.discordsrv.dependencies.jda.api.Permission;
import github.scarsz.discordsrv.dependencies.jda.api.entities.*;
import github.scarsz.discordsrv.dependencies.jda.api.exceptions.ErrorResponseException;
import github.scarsz.discordsrv.dependencies.jda.api.requests.ErrorResponse;
import github.scarsz.discordsrv.dependencies.jda.api.requests.restaction.ChannelAction;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

public final class DiscordAddon extends JavaPlugin {
 static DiscordAddon instance;
 static final String MAIN_GUILD="1565028890139697253", SMP_GUILD="1585656450288582810", SMP_COUNTER="1585665982620500059", SMP_INVITE="https://discord.gg/BYWewmdskT";
 static final List<String> MAIN_RANKS=List.of("spieler","hero","legend","platin","streamer","youtuber","builder","jrsupporter","supporter","supporterplus","moderator","moderatorplus","developer","admin","inhaber");
 static final List<String> SMP_RANKS=List.of("spieler","platin","streamer","youtuber","builder","supporter","moderator","developer","admin","inhaber");
 static final List<String> FIXED=List.of("Support 1","Support 2","Support 3","Team-Besprechung 1","Team-Besprechung 2","Team-Besprechung 3");
 static List<String> fixedNames(boolean smp){return smp?FIXED.subList(0,5):FIXED;}
 static boolean loungeName(String name,boolean smp){return name.toLowerCase(Locale.ROOT).contains("labereck")||smp&&SmpDiscordLayout.normalized(name).matches("voicechat(?:i|ii|iii|iv|v|vi|vii)");}
 static final Set<String> SENIOR=Set.of("supporter","supporterplus","moderator","moderatorplus","developer","admin","inhaber");
 static final Set<String> ALL_TEAM=Set.of("jrsupporter","supporter","supporterplus","moderator","moderatorplus","developer","admin","inhaber");
 static final long VIEW=Permission.VIEW_CHANNEL.getRawValue(), CONNECT=Permission.VOICE_CONNECT.getRawValue(), SPEAK=Permission.VOICE_SPEAK.getRawValue(), BASIC=VIEW|CONNECT|SPEAK;
 static final Map<String,Integer> MAIN_COLORS=new ConcurrentHashMap<>();
 static final Map<String,Integer> SMP_COLORS=Map.of("spieler",0x5555FF,"platin",0x55FFFF,"streamer",0x6340A3,"youtuber",0xAA0000,"builder",0x85D344,"supporter",0xFFFF55,"moderator",0xAA00AA,"developer",0xAA0000,"admin",0xFF5555,"inhaber",0x00AAAA);
 boolean smp;volatile boolean enabled;Plugin core;Path configPath,voicePath;YamlConfiguration cfg,voiceState;
 ScheduledExecutorService work;long lastWarn,nextMainPurge;SmpDiscordCommands smpCommands;
 final Map<String,Integer> originalMainColors=new HashMap<>();
 final java.util.concurrent.atomic.AtomicBoolean busy=new java.util.concurrent.atomic.AtomicBoolean();
 static String normalized(String s){return s.toLowerCase(Locale.ROOT).replace("+","plus").replaceAll("[^a-z]","");}
 static String label(String s){return switch(s){case "jrsupporter"->"JrSupporter";case "supporterplus"->"Supporter+";case "moderatorplus"->"Moderator+";case "youtuber"->"YouTuber";default->Character.toUpperCase(s.charAt(0))+s.substring(1);};}
 static int color(String rank,boolean smp){return (smp?SMP_COLORS:MAIN_COLORS).getOrDefault(rank,0xAAAAAA);}
 void warn(String m){long n=System.currentTimeMillis();if(n-lastWarn>=15000){lastWarn=n;getLogger().warning(m);}}
 @Override public void onEnable(){
  instance=this;Plugin main=Bukkit.getPluginManager().getPlugin("TPoD-Core"), other=Bukkit.getPluginManager().getPlugin("TPoD-SMP-Core");
  if((main==null)==(other==null)){getLogger().severe("Genau ein TPoD-Core muss installiert sein.");Bukkit.getPluginManager().disablePlugin(this);return;}
  core=main==null?other:main;smp=main==null;
  if(!core.isEnabled()){getLogger().severe("TPoD-Core ist nicht aktiviert.");Bukkit.getPluginManager().disablePlugin(this);return;}
  saveDefaultConfig();configPath=getDataFolder().toPath().resolve("config.yml");cfg=YamlConfiguration.loadConfiguration(configPath.toFile());voicePath=getDataFolder().toPath().resolve("voice-state.yml");voiceState=YamlConfiguration.loadConfiguration(voicePath.toFile());
  if(smp&&!SMP_INVITE.equals(cfg.getString("invite-url",""))){
   cfg.set("invite-url",SMP_INVITE);
   try{saveCfg();}catch(Exception ex){getLogger().warning("SMP Discord-Link konnte nicht gespeichert werden; der neue Link wird dennoch für diese Laufzeit verwendet.");}
  }
  if(smp&&!cfg.getBoolean("smp.statistics.counter-id-migrated107")){
   // User-confirmed existing channel. Keep future deliberate configuration changes.
   String old=cfg.getString("smp.statistics.total-channel-id","");
   if(!old.isBlank()&&!old.equals(SMP_COUNTER))cfg.set("smp.statistics.previous-total-channel-id107",old);
   cfg.set("smp.statistics.total-channel-id",SMP_COUNTER);cfg.set("smp.statistics.counter-id-migrated107",true);
   try{saveCfg();}catch(Exception ex){getLogger().warning("SMP Zähler-ID konnte nicht gespeichert werden; die bestätigte ID wird für diese Laufzeit verwendet.");}
  }
  if(!smp){try{captureMainColors();}catch(Exception e){getLogger().severe("Ingame-Rangfarben konnten nicht ermittelt werden. Bitte Core-Version prüfen.");Bukkit.getPluginManager().disablePlugin(this);return;}Bukkit.getScheduler().runTaskTimer(this,()->{try{captureMainColors();}catch(Exception ex){warn("Rangfarben nicht neu geladen; bisherige Farben bleiben erhalten.");}},600,600);}
  work=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"TPoD-Discord-Addon");t.setDaemon(true);return t;});
  enabled=cfg.getBoolean("enabled")&&cfg.getBoolean("setup-complete");
  if(smp){
   try{smpCommands=new SmpDiscordCommands(this);smpCommands.install();}
   catch(Exception ex){getLogger().severe("SMP-/discord-Befehl konnte nicht eingerichtet werden.");Bukkit.getPluginManager().disablePlugin(this);return;}
   if(enabled)try{SmpDiscordConfig.prepare(this);Discord640.install(this,bridgeConfig());}
   catch(Exception ex){enabled=false;getLogger().warning("SMP-Discord pausiert: "+safe(ex)+" Erneut tpoddiscord activate ausführen.");}
  }
  work.scheduleWithFixedDelay(()->{if(!enabled||smp||!busy.compareAndSet(false,true))return;try{mainRefresh();}catch(Exception ex){warn("Discord Hauptserver: "+safe(ex));}finally{busy.set(false);}},3,8,TimeUnit.SECONDS);
  getLogger().info("TPoD-Discord-Addon bereit ("+(smp?"SMP":"Hauptserver")+"). "+(enabled?"Aktiv.":"Konsole: tpoddiscord setup, danach tpoddiscord activate."));
 }
 private void captureMainColors()throws Exception{
  Class<?> c=Class.forName("de.maxzwo.tpodcore.RankColor446",true,core.getClass().getClassLoader());Method m=c.getDeclaredMethod("color",String.class);m.setAccessible(true);var actual=new HashMap<String,Integer>();var config=((JavaPlugin)core).getConfig();
  for(String rank:MAIN_RANKS){String key=rank.equals("supporterplus")?"supporter+":rank.equals("moderatorplus")?"moderator+":rank;
   String value=(String)m.invoke(null,key);var parsed=LegacyComponentSerializer.legacySection().deserialize(value+"X").color();
   // Core's RankColor446 defaults to §7 if a LuckPerms prefix is unavailable. Use the existing configured command-color then, not an arbitrary grey.
   if(parsed==null||parsed.value()==0xAAAAAA){String preferred=config.getString("rank-benefits.ranks."+key+".command-color","");if(!preferred.isBlank()){var fallback=LegacyComponentSerializer.legacyAmpersand().deserialize(preferred+"X").color();if(fallback!=null)parsed=fallback;}}
   if(parsed==null)throw new IllegalStateException("Rangfarbe "+rank);actual.put(rank,parsed.value());
  }MAIN_COLORS.putAll(actual);
 }
 @Override public void onDisable(){enabled=false;if(smp)Discord640.close();if(smpCommands!=null)smpCommands.close();if(work!=null)work.shutdownNow();instance=null;}
 private String safe(Throwable ex){String base=DiscordSync647.error(ex);return ex instanceof IllegalStateException&&ex.getMessage()!=null?ex.getMessage():base;}
 private String gid(){return smp?SMP_GUILD:MAIN_GUILD;}
 private JDA jda(){if(!DiscordSRV.isReady||DiscordSRV.getPlugin().getJda()==null)throw new IllegalStateException("DiscordSRV ist noch nicht verbunden.");return DiscordSRV.getPlugin().getJda();}
 private Guild guild(){Guild g=jda().getGuildById(gid());if(g==null)throw new IllegalStateException("Bot ist nicht Mitglied des erwarteten Discord-Servers "+gid());return g;}
 private void saveCfg() throws Exception{LuxuryAccounts582.atomic(cfg,configPath);}
 void saveVoice() throws Exception{LuxuryAccounts582.atomic(voiceState,voicePath);}
 String smpRank(UUID id)throws Exception{
  Field f=core.getClass().getDeclaredField("ranks");f.setAccessible(true);Object ranks=f.get(core);if(ranks==null)throw new IllegalStateException("SMP-Ränge nicht geladen");
  Method rank=ranks.getClass().getDeclaredMethod("rank",UUID.class);rank.setAccessible(true);int i=((Number)rank.invoke(ranks,id)).intValue();
  Field ids=ranks.getClass().getDeclaredField("IDS");ids.setAccessible(true);Object list=ids.get(null);if(!(list instanceof List<?> l)||i<0||i>=l.size()||!SMP_RANKS.contains(l.get(i).toString()))throw new IllegalStateException("Unbekannter SMP-Rang");
  return l.get(i).toString();
 }
 @Override public boolean onCommand(CommandSender sender,Command cmd,String lab,String[] args){
  if(!(sender instanceof ConsoleCommandSender)){sender.sendMessage("Dieser Befehl ist ausschließlich für die Minecraft-Konsole.");return true;}
  if(args.length!=1){sender.sendMessage("tpoddiscord status | setup | activate | pause | forums");return true;}
  String action=args[0].toLowerCase(Locale.ROOT);
  if(action.equals("status")){sender.sendMessage("TPoD-Discord-Addon "+getDescription().getVersion()+": "+(smp?"SMP":"Hauptserver")+", Guild "+gid()+", Setup="+cfg.getBoolean("setup-complete")+", aktiviert="+enabled+(smp?", Online-Zähler-ID="+cfg.getString("smp.statistics.total-channel-id",SMP_COUNTER):""));if(smp&&Discord640.bridge instanceof DiscordBridge640 b)sender.sendMessage("Discord-Verifizierung bereit="+b.ready()+" | SMP Foren: "+b.community.layout.forums.lastStatus);return true;}
  if(action.equals("forums")){
   if(!smp){sender.sendMessage("Dieser Befehl ist nur für TPoD-SMP.");return true;}
   if(!enabled){sender.sendMessage("SMP-Addon noch nicht aktiviert: tpoddiscord activate");return true;}
   if(!(Discord640.bridge instanceof DiscordBridge640 b)){sender.sendMessage("Discord-Addon noch nicht eingerichtet. tpoddiscord status und Startmeldungen prüfen.");return true;}
   b.submit(()->b.community.layout.forums.refresh(true));
   sender.sendMessage("SMP Forum-Reparatur und Systemmeldungsprüfung gestartet. Ergebnis erscheint in der Konsole.");return true;
  }
  if(!Set.of("setup","activate","pause").contains(action)){sender.sendMessage("tpoddiscord status | setup | activate | pause | forums");return true;}
  if(work==null||!busy.compareAndSet(false,true)){sender.sendMessage("Ein Discord-Vorgang läuft bereits. Bitte erneut versuchen.");return true;}
  if(action.equals("pause")){enabled=false;if(smp)Discord640.close();}
  work.execute(()->{try{
   switch(action){
    case "setup"->{if(enabled)throw new IllegalStateException("Zuerst tpoddiscord pause ausführen.");cfg.set("setup-complete",false);saveCfg();setup();cfg.set("setup-complete",true);saveCfg();getLogger().info("Discord-Setup abgeschlossen. Erst nach tpoddiscord activate laufen Synchronisierung, Verifizierung und Ticket-Sprachkanäle.");}
    case "activate"->{if(enabled)throw new IllegalStateException("Bereits aktiv.");if(!cfg.getBoolean("setup-complete"))throw new IllegalStateException("Zuerst tpoddiscord setup ausführen.");Guild g=guild();if(smp){if(!g.getId().equals(SMP_GUILD))throw new IllegalStateException("Falscher SMP-Discord");try{Bukkit.getScheduler().callSyncMethod(this,()->{SmpDiscordConfig.prepare(this);return null;}).get(30,TimeUnit.SECONDS);}
     catch(ExecutionException ex){if(ex.getCause() instanceof IllegalStateException ie)throw ie;throw new IllegalStateException("SMP-DiscordSRV-Konfiguration konnte nicht übernommen werden.");}
     bridgeConfig();}cfg.set("enabled",true);saveCfg();enabled=true;if(smp)Bukkit.getScheduler().runTask(this,()->{if(enabled)Discord640.install(this,bridgeConfig());});getLogger().info("Discord-Addon aktiviert.");}
    case "pause"->{cfg.set("enabled",false);saveCfg();getLogger().info("Discord-Addon pausiert. Bestehende Kanäle/Rollen unverändert.");}
   }
  }catch(Exception ex){getLogger().warning("Discord-Setup: "+safe(ex));}finally{busy.set(false);}});
  sender.sendMessage("Discord-Vorgang gestartet. Ergebnis erscheint in der Konsole.");return true;
 }
 YamlConfiguration coreConfig(){return YamlConfiguration.loadConfiguration(core.getDataFolder().toPath().resolve("discord-system.yml").toFile());}
 private Map<String,String> roleMap(YamlConfiguration data,String prefix,List<String> allowed,Guild g)throws Exception{
  Map<String,String> out=new LinkedHashMap<>();
  for(String rank:allowed){String id=data.getString(prefix+rank,"");if(id.isBlank()&&rank.endsWith("plus"))id=data.getString(prefix+rank.replace("plus","+"),"");if(!id.matches("[0-9]{15,22}"))throw new IllegalStateException("Rang-ID für "+rank+" fehlt.");
   Role r=g.getRoleById(id);if(r==null||r.isManaged()||r.isPublicRole()||!g.getSelfMember().canInteract(r))throw new IllegalStateException("Rolle "+rank+" fehlt oder liegt über der Bot-Rolle.");out.put(rank,id);}
  if(new HashSet<>(out.values()).size()!=out.size())throw new IllegalStateException("Rangrollen müssen unterschiedliche IDs besitzen.");return out;
 }
 private void requirePerms(Guild g){Member self=g.getSelfMember();if(!self.hasPermission(Permission.MANAGE_ROLES,Permission.MANAGE_CHANNEL,Permission.VIEW_CHANNEL))throw new IllegalStateException("Bot benötigt Rollen und Kanäle verwalten sowie Kanäle ansehen.");}
 private void setup()throws Exception{
  Guild g=guild();requirePerms(g);if(!smp){YamlConfiguration main=coreConfig();if(!MAIN_GUILD.equals(main.getString("guild-id")))throw new IllegalStateException("Haupt-Core guild-id weicht ab.");roleMap(main,"rank-roles.",MAIN_RANKS,g);String cat=voiceCategory(g,false);if(cat==null)throw new IllegalStateException("Laberecke-Kategorie nicht eindeutig. voice-category-id in der Addon-Config eintragen und Setup erneut ausführen.");cfg.set("voice-category-id",cat);saveCfg();return;}
  // SMP setup only creates or references exact roles/channels. Existing unrelated roles/channels and messages are never removed.
  for(String rank:SMP_RANKS){Role role=lookupRole(g,cfg.getString("smp.rank-roles."+rank,""),label(rank),true);cfg.set("smp.rank-roles."+rank,role.getId());saveCfg();}
  Role verified=lookupRole(g,cfg.getString("smp.verified-role-id",""),"Verifiziert",true);cfg.set("smp.verified-role-id",verified.getId());saveCfg();
  Map<String,String> rankIds=roleMap(cfg,"smp.rank-roles.",SMP_RANKS,g);if(rankIds.containsValue(verified.getId()))throw new IllegalStateException("Verifiziert und Rangrolle dürfen nicht identisch sein.");
  // Only rank positions are moved; no guild permissions are assigned by setup.
  try{var order=g.modifyRolePositions(true);List<Role> oldOrder=new ArrayList<>(order.getCurrentOrder());List<Integer> positions=new ArrayList<>();for(int i=0;i<oldOrder.size();i++)if(rankIds.containsValue(oldOrder.get(i).getId()))positions.add(i);if(positions.size()==SMP_RANKS.size()){List<Role> next=new ArrayList<>(oldOrder);for(int i=0;i<positions.size();i++)next.set(positions.get(i),g.getRoleById(rankIds.get(SMP_RANKS.get(i))));Map<String,Integer> byId=new HashMap<>();for(int i=0;i<next.size();i++)byId.put(next.get(i).getId(),i);if(!oldOrder.equals(next))order.sortOrder(Comparator.comparingInt(r->byId.get(r.getId()))).complete();}}catch(Exception ex){warn("Rangreihenfolge bitte im Discord-Portal kontrollieren: "+safe(ex));}
  TextChannel check=lookupText(g,cfg.getString("smp.verification-channel-id",""),"verifizierung",null,true);cfg.set("smp.verification-channel-id",check.getId());saveCfg();
  Category cat=lookupCategory(g,cfg.getString("smp.tickets.category-id",""),"Tickets",true);cfg.set("smp.tickets.category-id",cat.getId());saveCfg();
  TextChannel t=lookupText(g,cfg.getString("smp.tickets.channel-id",""),"tickets",null,true);cfg.set("smp.tickets.channel-id",t.getId());saveCfg();
  TextChannel team=lookupText(g,cfg.getString("smp.team-overview.channel-id",""),"team",null,true);cfg.set("smp.team-overview.channel-id",team.getId());saveCfg();
  String vc=voiceCategory(g,true);cfg.set("voice-category-id",vc);saveCfg();
  // Team overview and ticket panel are readable only by verified members. No message sending by players.
  long view=Permission.VIEW_CHANNEL.getRawValue(),write=Permission.MESSAGE_WRITE.getRawValue(),history=Permission.MESSAGE_READ.getRawValue();
  for(TextChannel c:List.of(t,team)){backup(c,"setup-text");c.getManager().putPermissionOverride(g.getPublicRole(),0,view|write).putPermissionOverride(verified,view|history,write).putPermissionOverride(g.getSelfMember(),view|write|history,0).reason("TPoD SMP öffentliche Panels erst nach Verifizierung").complete();}
  // Ensure verification channel is accessible; preserve other rights for review.
  backup(check,"setup-text");check.getManager().putPermissionOverride(g.getPublicRole(),view|write|history,0).putPermissionOverride(g.getSelfMember(),view|write|history|Permission.MESSAGE_MANAGE.getRawValue()|Permission.MESSAGE_EMBED_LINKS.getRawValue(),0).reason("TPoD SMP Verifizierung").complete();
  // Ticket category itself is private; tickets and voice channels have their own precise overrides.
  backup(cat,"setup-category");cat.getManager().putPermissionOverride(g.getPublicRole(),0,view).reason("TPoD private Tickets").complete();
  // Existing main-server-specific ranks are never assigned on SMP; any preexisting legacy roles are left untouched for manual review.
 }
 private Role lookupRole(Guild g,String id,String name,boolean create)throws Exception{
  Role r=id.isBlank()?null:g.getRoleById(id);if(!id.isBlank()&&r==null)throw new IllegalStateException("Gespeicherte Rolle "+name+" nicht gefunden.");
  if(r==null){List<Role> found=g.getRolesByName(name,true);if(found.size()>1)throw new IllegalStateException("Mehrdeutige Rolle "+name+"; ID eintragen.");if(found.size()==1)r=found.get(0);}
  if(r==null&&create)r=g.createRole().setName(name).setPermissions(0L).reason("TPoD SMP Rangsetup").complete();
  if(r==null||r.isManaged()||r.isPublicRole()||!g.getSelfMember().canInteract(r))throw new IllegalStateException("Rolle "+name+" nicht verwaltbar; Bot höher setzen.");return r;
 }
 private Category lookupCategory(Guild g,String id,String name,boolean create)throws Exception{
  Category c=id.isBlank()?null:g.getCategoryById(id);if(!id.isBlank()&&c==null)throw new IllegalStateException("Kategorie "+name+" nicht gefunden.");
  if(c==null){List<Category> matches=g.getCategoriesByName(name,true);if(matches.size()>1)throw new IllegalStateException("Kategorie "+name+" nicht eindeutig.");if(matches.size()==1)c=matches.get(0);}
  if(c==null&&create){var action=g.createCategory(name);if(name.equalsIgnoreCase("Tickets"))action.clearPermissionOverrides().addPermissionOverride(g.getPublicRole(),0,VIEW).addPermissionOverride(g.getSelfMember(),VIEW|Permission.MANAGE_CHANNEL.getRawValue(),0);c=action.reason("TPoD SMP Einrichtung").complete();}if(c==null)throw new IllegalStateException("Kategorie "+name+" fehlt.");return c;
 }
 private TextChannel lookupText(Guild g,String id,String name,Category cat,boolean create)throws Exception{
  TextChannel c=id.isBlank()?null:g.getTextChannelById(id);if(!id.isBlank()&&c==null)throw new IllegalStateException("Textkanal "+name+" nicht gefunden.");
  if(c==null){List<TextChannel> found=g.getTextChannelsByName(name,true);if(found.size()>1)throw new IllegalStateException("Textkanal "+name+" ist mehrdeutig; ID eintragen.");if(found.size()==1)c=found.get(0);}
  if(c==null&&create)c=g.createTextChannel(name,cat).clearPermissionOverrides().addPermissionOverride(g.getPublicRole(),0,VIEW).addPermissionOverride(g.getSelfMember(),VIEW|Permission.MESSAGE_WRITE.getRawValue()|Permission.MESSAGE_READ.getRawValue(),0).reason("TPoD SMP Einrichtung").complete();
  if(c==null)throw new IllegalStateException("Textkanal "+name+" fehlt.");return c;
 }
 private String voiceCategory(Guild g,boolean create)throws Exception{
  String id=cfg.getString("voice-category-id","");if(!id.isBlank()){if(g.getCategoryById(id)==null)throw new IllegalStateException("voice-category-id gehört nicht zum erwarteten Server.");return id;}
  Set<String> categories=new HashSet<>();for(VoiceChannel v:g.getVoiceChannels())if(loungeName(v.getName(),smp)&&v.getParent()!=null)categories.add(v.getParent().getId());
  if(categories.size()==1)return categories.iterator().next();if(categories.size()>1)throw new IllegalStateException("Laberecken sind in mehreren Kategorien; voice-category-id eintragen.");
  if(!create)return null;return lookupCategory(g,"","Sprachkanäle",true).getId();
 }
 private YamlConfiguration bridgeConfig(){
  YamlConfiguration out=new YamlConfiguration();
  out.set("guild-id",SMP_GUILD);out.set("invite-url",SMP_INVITE);out.set("verification-channel-id",cfg.getString("smp.verification-channel-id",""));out.set("verified-role-id",cfg.getString("smp.verified-role-id",""));out.set("verification-channel-name","verifizierung");
  out.set("tickets.enabled",true);out.set("tickets.channel-id",cfg.getString("smp.tickets.channel-id",""));out.set("tickets.category-id",cfg.getString("smp.tickets.category-id",""));out.set("tickets.use-team-ranks",true);out.set("tickets.support-role-ids",List.of());
  out.set("team-overview.channel-id",cfg.getString("smp.team-overview.channel-id",""));out.set("statistics.total-channel-id",cfg.getString("smp.statistics.total-channel-id",SMP_COUNTER));for(String rank:SMP_RANKS)out.set("rank-roles."+rank,cfg.getString("smp.rank-roles."+rank,""));
  out.set("permissions.manage-verification-channel",true);out.set("permissions.manage-public-channels",true);out.set("ranks.show-separately",true);out.set("panels.enabled",true);out.set("panels.voice-hours",SmpSupportHours.LINES);out.set("panels.roles-apply-style",true);out.set("panels.ticket-night-note","Beachte, dass unser Team nicht jederzeit erreichbar ist.");return out;
 }
 private void mainRefresh() throws Exception{
  Guild g=guild();requirePerms(g);YamlConfiguration main=coreConfig();
  if(!MAIN_GUILD.equals(main.getString("guild-id")))throw new IllegalStateException("Haupt-Core guild-id weicht ab.");Map<String,String> ranks=roleMap(main,"rank-roles.",MAIN_RANKS,g);
  for(var entry:ranks.entrySet()){Role r=g.getRoleById(entry.getValue());int rgb=color(entry.getKey(),false);if(r.getColorRaw()!=rgb){String key="original-colors."+r.getId();if(!voiceState.contains(key)){voiceState.set(key,r.getColorRaw());saveVoice();}r.getManager().setColor(rgb).reason("TPoD: Rangfarbe wie ingame").complete();}}
  Path state=core.getDataFolder().toPath().resolve("discord-state.yml");YamlConfiguration ticketState=new YamlConfiguration();if(Files.isRegularFile(state))ticketState.load(state.toFile());
  String ticketCategory=main.getString("tickets.category-id","");
  purgeMainClosed(g,ticketState,ticketCategory);
  voices(g,ranks,ticketState,ticketCategory,false);
 }
 // The main Core owns its own discord-state.yml. Keep the expiry
 // observation in the addon's separate persisted state; never edit Core's file.
 void purgeMainClosed(Guild guild,YamlConfiguration tickets,String category)throws Exception{
  long now=System.currentTimeMillis();if(now<nextMainPurge||!MAIN_GUILD.equals(guild.getId())||!category.matches("[0-9]{15,22}"))return;nextMainPurge=now+60_000;
  var sec=tickets.getConfigurationSection("tickets");if(sec==null)return;
  for(String id:sec.getKeys(false)){if(!id.matches("[0-9]{15,22}")||!sec.getBoolean(id+".closed"))continue;
   long number=sec.getLong(id+".number");String owner=sec.getString(id+".owner","");if(number<=0||!owner.matches("[0-9]{15,22}"))continue;
   String k="main-closed105."+id;if(voiceState.getLong(k+".deleted-at")>0)continue;long closed=voiceState.getLong(k+".closed-at");
   if(closed<=0){voiceState.set(k+".closed-at",now);saveVoice();continue;}if(!DiscordCommunity644.expired(closed,now))continue;
   TextChannel c=guild.getTextChannelById(id);if(c==null)continue;if(c.getParent()==null||!c.getParent().getId().equals(category)||!(c.getName().equals("geschlossen-"+number)||c.getName().equals(Long.toString(number))))continue;
   try{c.delete().reason("TPoD: geschlossenes Ticket seit 24 Stunden").complete();voiceState.set(k+".deleted-at",now);saveVoice();}catch(Exception ex){warn("Geschlossenes Ticket "+id+" konnte nicht gelöscht werden: "+DiscordSync647.error(ex));}
  }
 }
 record Over(int type,long allow,long deny){}
 static Map<String,Over> desired(Guild g,Map<String,String> ranks,Set<String> team,String owner){
  Map<String,Over> out=new LinkedHashMap<>();out.put(g.getId(),new Over(0,0,VIEW|CONNECT));
  for(var e:ranks.entrySet())if(team.contains(e.getKey()))out.put(e.getValue(),new Over(0,BASIC,0));out.put(g.getSelfMember().getId(),new Over(1,BASIC|Permission.MANAGE_CHANNEL.getRawValue(),0));
  if(owner!=null&&!owner.isBlank()&&!owner.equals(g.getSelfMember().getId()))out.put(owner,new Over(1,0,VIEW|CONNECT));return out;
 }
 private void backup(GuildChannel ch,String key)throws Exception{
  String k="backups."+key+"."+ch.getId();if(voiceState.contains(k))return;List<Map<String,Object>> rights=new ArrayList<>();
  for(var o:ch.getPermissionOverrides())rights.add(Map.of("id",o.getId(),"type",o.isMemberOverride()?1:0,"allow",Long.toUnsignedString(o.getAllowedRaw()),"deny",Long.toUnsignedString(o.getDeniedRaw())));
  voiceState.set(k+".name",ch.getName());voiceState.set(k+".overrides",rights);saveVoice();
 }
 private void secure(VoiceChannel ch,Map<String,Over> required)throws Exception{
  Map<String,Over> current=new HashMap<>();for(var p:ch.getPermissionOverrides())current.put(p.getId(),new Over(p.isMemberOverride()?1:0,p.getAllowedRaw(),p.getDeniedRaw()));
  if(current.equals(required))return;backup(ch,"voice");var m=ch.getManager();
  for(String id:current.keySet())if(!required.containsKey(id))m.removePermissionOverride(Long.parseUnsignedLong(id));
  for(var e:required.entrySet()){if(e.getValue().equals(current.get(e.getKey())))continue;long id=Long.parseUnsignedLong(e.getKey());Over p=e.getValue();if(p.type==1)m.putMemberPermissionOverride(id,p.allow,p.deny);else m.putRolePermissionOverride(id,p.allow,p.deny);}
  m.reason("TPoD privater Team-Sprachkanal").complete();
 }
 private VoiceChannel createVoice(Guild g,Category parent,String name,Map<String,Over> required){
  ChannelAction<VoiceChannel> a=g.createVoiceChannel(name,parent).clearPermissionOverrides();for(var e:required.entrySet()){long id=Long.parseUnsignedLong(e.getKey());Over p=e.getValue();if(p.type==1)a.addMemberPermissionOverride(id,p.allow,p.deny);else a.addRolePermissionOverride(id,p.allow,p.deny);}return a.reason("TPoD privater Team-Sprachkanal").complete();
 }
 private String memberIfPresent(Guild g,String id){if(id==null||!id.matches("[0-9]{15,22}"))return null;try{if(g.getMemberById(id)!=null)return id;return g.retrieveMemberById(id).complete()!=null?id:null;}catch(ErrorResponseException e){if(e.getErrorResponse()==ErrorResponse.UNKNOWN_MEMBER)return null;throw e;}}
 synchronized void voices(Guild g,Map<String,String> ranks,YamlConfiguration tickets,String ticketCategory,boolean forSmp)throws Exception{
  if(!enabled||!gid().equals(g.getId())||forSmp!=smp)return;requirePerms(g);
  String previous=voiceCategory(g,false);String oldSupport=tickets.getString(SmpDiscordLayout.ROOT+".ids.category-support","");String id=forSmp&&tickets.getBoolean(SmpDiscordLayout.ROOT+".meetings-ready105")?tickets.getString(SmpDiscordLayout.ROOT+".ids.category-meetings",previous):forSmp&&tickets.getBoolean(SmpDiscordLayout.ROOT+".support-ready104")?oldSupport:previous;if(id==null)throw new IllegalStateException("Kategorie für Support-/Team-Kanäle fehlt.");
  Category cat=g.getCategoryById(id);if(cat==null)throw new IllegalStateException("Voice-Kategorie fehlt.");
  Map<String,Over> fixedRights=desired(g,ranks,SENIOR,null);if(forSmp){String verified=cfg.getString("smp.verified-role-id","");if(verified.matches("[0-9]{15,22}"))fixedRights.put(verified,new Over(0,VIEW,CONNECT|SPEAK));}List<VoiceChannel> fixed=new ArrayList<>();
  List<String> names=fixedNames(forSmp);for(int i=0;i<names.size();i++){String name=names.get(i),key="fixed."+i;String stored=voiceState.getString(key,"");VoiceChannel v=stored.isBlank()?null:g.getVoiceChannelById(stored);
   if(v!=null&&(v.getParent()==null||!v.getParent().getId().equals(id))){
    if(forSmp&&v.getParent()!=null&&(v.getParent().getId().equals(previous)||v.getParent().getId().equals(oldSupport))&&v.getName().equalsIgnoreCase(name)){backup(v,"support-move104");v.getManager().setParent(cat).reason("TPoD SMP Support-Ecke").complete();}
    else throw new IllegalStateException("Verwalteter Sprachkanal liegt in anderer Kategorie: "+name);
   }
   if(v==null){List<VoiceChannel> found=cat.getVoiceChannels().stream().filter(c->c.getName().equalsIgnoreCase(name)).toList();if(found.size()>1)throw new IllegalStateException("Sprachkanal "+name+" doppelt vorhanden.");
    if(found.isEmpty()&&forSmp){List<VoiceChannel> prior=new ArrayList<>();Set<String> older=new HashSet<>();if(previous!=null)older.add(previous);if(!oldSupport.isBlank())older.add(oldSupport);older.remove(id);
     for(String oldId:older){Category oldCat=g.getCategoryById(oldId);if(oldCat!=null)prior.addAll(oldCat.getVoiceChannels().stream().filter(c->c.getName().equalsIgnoreCase(name)).toList());}
     if(prior.size()>1)throw new IllegalStateException("Sprachkanal "+name+" doppelt vorhanden.");if(prior.size()==1){v=prior.getFirst();backup(v,"meetings-move105");v.getManager().setParent(cat).reason("TPoD SMP Besprechungen").complete();}
    }
    if(v==null)v=found.isEmpty()?createVoice(g,cat,name,fixedRights):found.get(0);voiceState.set(key,v.getId());saveVoice();}
   secure(v,fixedRights);if(!name.equals(v.getName()))v.getManager().setName(name).reason("TPoD Kanalname").complete();fixed.add(v);
  }
  // Reorder only managed fixed voice channels before the first public lounge.
  List<VoiceChannel> old=cat.getVoiceChannels();List<VoiceChannel> reordered=new ArrayList<>(old);reordered.removeAll(fixed);int at=0;for(int i=0;i<reordered.size();i++)if(loungeName(reordered.get(i).getName(),forSmp)){at=i;break;}reordered.addAll(at,fixed);
  if(old.containsAll(fixed)&&!old.equals(reordered)){var action=cat.modifyVoiceChannelPositions();Map<String,Integer> position=new HashMap<>();for(int i=0;i<reordered.size();i++)position.put(reordered.get(i).getId(),i);action.sortOrder(Comparator.comparingInt(c->position.getOrDefault(c.getId(),Integer.MAX_VALUE))).complete();}
  if(forSmp)return; // SMP ticket voices are now owned by SmpTicketVoice114.
  // Ticket voice channels are tied to the authoritative ticket records, never inferred from names.
  var sec=tickets.getConfigurationSection("tickets");if(sec==null)return;
  for(String textId:new ArrayList<>(sec.getKeys(false)))try{ticketVoice(g,ranks,tickets,ticketCategory,forSmp,textId);}catch(Exception ex){warn("Ticket-Sprachkanal "+textId+": "+DiscordSync647.error(ex));}
 }
 synchronized VoiceChannel ticketVoice(Guild g,Map<String,String> ranks,YamlConfiguration tickets,String ticketCategory,boolean forSmp,String textId)throws Exception{
   if(!enabled||!gid().equals(g.getId())||forSmp!=smp||!ticketCategory.matches("[0-9]{15,22}")||!textId.matches("[0-9]{15,22}"))return null;
   var sec=tickets.getConfigurationSection("tickets");if(sec==null)return null;Category tc=g.getCategoryById(ticketCategory);if(tc==null)return null;
   String owner=sec.getString(textId+".owner","");long no=sec.getLong(textId+".number",0);if(!owner.matches("[0-9]{15,22}")||no<=0)return null;
   String k="tickets."+textId;String voiceId=voiceState.getString(k+".voice","");VoiceChannel v=voiceId.isBlank()?null:g.getVoiceChannelById(voiceId);
   TextChannel text=g.getTextChannelById(textId);
   boolean closed=sec.getBoolean(textId+".closed")||text==null;
   if(closed){
    if(v!=null){if(v.getParent()==null||!v.getParent().getId().equals(voiceState.getString(k+".category",""))||!v.getName().equals("Ticket #"+no)){warn("Ticket-Voice wurde extern geändert; nicht automatisch gelöscht: "+voiceId);return null;}v.delete().reason("TPoD Ticket geschlossen").complete();}
    if(!voiceId.isBlank()){voiceState.set(k,null);saveVoice();}return null;
   }
   String support=tickets.getString(SmpDiscordLayout.ROOT+".ids.category-support","");
   if(text.getParent()==null||!(text.getParent().getId().equals(ticketCategory)||forSmp&&text.getParent().getId().equals(support)))return null;
   String voiceName="Ticket #"+no;String present=memberIfPresent(g,owner);Map<String,Over> rights=desired(g,ranks,forSmp?SENIOR:ALL_TEAM,present);
   if(forSmp&&present!=null&&sec.getBoolean(textId+".voice-open"))rights.put(present,new Over(1,BASIC,0));
   if(v!=null&&(v.getParent()==null||!v.getParent().getId().equals(ticketCategory)||!v.getName().equals(voiceName)))throw new IllegalStateException("Ticket-Voice wurde extern geändert: "+voiceId);
   if(v==null){List<VoiceChannel> existing=tc.getVoiceChannels().stream().filter(c->c.getName().equalsIgnoreCase(voiceName)).toList();if(!existing.isEmpty()){warn("Ticket-Sprachkanal "+voiceName+" schon vorhanden, aber nicht zugeordnet. Keine Übernahme/Löschung ohne gespeicherte ID.");return null;}v=createVoice(g,tc,voiceName,rights);voiceState.set(k+".voice",v.getId());voiceState.set(k+".category",ticketCategory);saveVoice();}
   secure(v,rights);return v;

 }
}
