package de.maxzwo.tpoddiscord;
import java.util.*;import com.google.gson.*;import org.bukkit.Bukkit;import org.bukkit.configuration.file.YamlConfiguration;
import github.scarsz.discordsrv.dependencies.jda.api.entities.*;
import github.scarsz.discordsrv.dependencies.jda.api.exceptions.ErrorResponseException;
import github.scarsz.discordsrv.dependencies.jda.api.requests.ErrorResponse;
import github.scarsz.discordsrv.dependencies.jda.api.utils.data.DataObject;
import github.scarsz.discordsrv.dependencies.jda.internal.requests.*;
final class DiscordCommunity644 {
 static volatile int total;
 static void capture(){total=Bukkit.getOnlinePlayers().size();}
 static String identity(String name){return name.replace('&','＆').replace('§','﹠').replace('\n',' ').replace('\r',' ');}
 static long nextTicket(YamlConfiguration state){long n=state.getLong("ticket-sequence644",0);var sec=state.getConfigurationSection("tickets");if(sec!=null)for(String id:sec.getKeys(false))n=Math.max(n,sec.getLong(id+".number",0));if(n==Long.MAX_VALUE)throw new IllegalStateException("Ticketnummern erschöpft");return n+1;}
 final DiscordBridge640 bridge;final SmpDiscordLayout layout;long nextTeam,nextVoice,nextUnlinked,nextStats,nextSupport,nextPurge;volatile boolean statsPending,supportPending; volatile boolean counterConfirmed;
 DiscordCommunity644(DiscordBridge640 b){bridge=b;layout=new SmpDiscordLayout(b);}
 void refreshVoice(){try{DiscordAddon.instance.voices(bridge.guild,bridge.roles,bridge.state,bridge.ticketCategoryId,true);}catch(Exception ex){bridge.warn("Ticket-Sprachkanal: "+DiscordSync647.error(ex));}}
 void refresh(){long now=System.currentTimeMillis();if(now>=nextPurge){nextPurge=now+60_000;purgeClosed(now);}
  if(now>=nextUnlinked){nextUnlinked=now+60_000;bridge.reconcileUnlinked();}
  if(now>=nextVoice){nextVoice=now+10_000;refreshVoice();}
  if(now>=nextSupport){nextSupport=now+60_000;try{supportHours();}catch(Exception ex){accessWarning("Wartekanal",ex);}}
  if(now>=nextStats){nextStats=now+60_000;try{stats();}catch(Exception ex){accessWarning("Online-Zähler "+counterId(Discord640.config.getString("statistics.total-channel-id",""),layout.remembered("players")),ex);}}
  if(now>=nextTeam){nextTeam=now+30_000;try{team();}catch(Exception ex){bridge.warn("SMP Serverteam: "+DiscordSync647.error(ex));}}
 }
 void accessWarning(String what,Throwable ex){String error=ex instanceof IllegalStateException&&ex.getMessage()!=null?ex.getMessage():DiscordSync647.error(ex);bridge.gate.notice("smp:"+what+":"+error,"SMP "+what+": "+error+". Bei 50001 Bot-Rolle direkt im Sprachkanal zulassen: Kanäle ansehen, Verbinden, Kanäle verwalten.");}
 static boolean expired(long closed,long now){return closed>0&&closed<=now&&now-closed>=86_400_000L;}
 void purgeClosed(long now){
  var sec=bridge.state.getConfigurationSection("tickets");if(sec==null)return;
  for(String id:new ArrayList<>(sec.getKeys(false))){
   if(!id.matches("[0-9]{15,22}")||!sec.getBoolean(id+".closed")||sec.getLong(id+".deleted-at")>0)continue;
   long closed=sec.getLong(id+".closed-at");if(closed<=0){sec.set(id+".closed-at",now);bridge.save();continue;}
   if(!expired(closed,now))continue;
   long number=sec.getLong(id+".number");String owner=sec.getString(id+".owner","");
   if(number<=0||!owner.matches("[0-9]{15,22}"))continue;
   try{
    TextChannel c=bridge.guild.getTextChannelById(id);
    if(c==null){ // A cache miss is not proof of deletion.
     JsonObject raw;try{raw=rest(Route.get("channels/{channel_id}"),null,id);}catch(ErrorResponseException ex){if(ex.getErrorResponse()==ErrorResponse.UNKNOWN_CHANNEL){sec.set(id+".deleted-at",now);bridge.save();continue;}throw ex;}
     if(raw==null)continue; // wait for refreshed cache before making changes
     continue;
    }
    if(!c.getGuild().getId().equals(bridge.guildId)||c.getParent()==null||!c.getParent().getId().equals(bridge.ticketCategoryId)||!(c.getName().equals("geschlossen-"+number)||c.getName().equals(Long.toString(number)))){bridge.gate.notice("purge:"+id,"Geschlossenes Ticket "+id+" wurde umbenannt/verschoben; keine automatische Löschung.");continue;}
    c.delete().reason("TPoD: geschlossenes Ticket seit 24 Stunden").complete();sec.set(id+".deleted-at",now);bridge.save();
   }catch(Exception ex){bridge.gate.notice("purge:"+id+":"+DiscordSync647.error(ex),"Geschlossenes Ticket "+id+" konnte nicht gelöscht werden: "+DiscordSync647.error(ex));}
  }
 }
 static String counterName(int total){return "🌍 SMP: "+Math.max(0,total)+" Spieler";}
 static String counterId(String configured,String remembered){
  return configured!=null&&!configured.isBlank()?configured:DiscordAddon.SMP_COUNTER;
 }
 static JsonArray counterRights(JsonArray old,String guild,String verified,String bot,Set<String> managed){
  JsonArray next=old==null?new JsonArray():old.deepCopy();
  long voice=SmpDiscordLayout.VIEW|SmpDiscordLayout.CONNECT|SmpDiscordLayout.SPEAK;
  merge(next,guild,0,0,voice);
  for(JsonElement entry:next){
   JsonObject o=entry.getAsJsonObject();String holder=o.get("id").getAsString();
   if(holder.equals(guild)||holder.equals(verified)||holder.equals(bot)||o.get("type").getAsInt()!=0||!managed.contains(holder))continue;
   o.addProperty("allow",Long.toUnsignedString(DiscordGate650.bits(o,"allow")&~(SmpDiscordLayout.CONNECT|SmpDiscordLayout.SPEAK)));
  }
  merge(next,verified,0,SmpDiscordLayout.VIEW,SmpDiscordLayout.CONNECT|SmpDiscordLayout.SPEAK);
  merge(next,bot,1,voice|github.scarsz.discordsrv.dependencies.jda.api.Permission.MANAGE_CHANNEL.getRawValue(),0);return next;
 }
 void stats(){
  if(statsPending)return;
  String id=counterId(Discord640.config.getString("statistics.total-channel-id",""),layout.remembered("players"));
  JsonObject channel=ownedVoice(id);
  if(channel==null)throw new IllegalStateException("Zähler "+id+" nicht als Sprachkanal auf dem SMP gefunden; dem Bot in diesem Kanal Zugriff geben.");
  layout.remember("players",id);
  JsonArray old=channel.getAsJsonArray("permission_overwrites"),next=counterRights(old,bridge.guildId,bridge.verifiedId,bridge.guild.getSelfMember().getId(),new HashSet<>(bridge.roles.values()));
  if(!SmpDiscordLayout.comparable(old).equals(SmpDiscordLayout.comparable(next))){JsonObject payload=new JsonObject();payload.add("permission_overwrites",next);rest(Route.patch("channels/{channel_id}"),payload,id);}
  String name=counterName(total);
  if(name.equals(SmpDiscordLayout.name(channel))){confirmCounter(id,name);return;}
  renameVoice(id,name,false);
 }
 void confirmCounter(String id,String name){if(!counterConfirmed&&Discord640.plugin!=null){counterConfirmed=true;Discord640.plugin.getLogger().info("SMP Online-Zähler "+id+" bestätigt: "+name);}}
 void renameVoice(String id,String name,boolean waiting){
  if(waiting?supportPending:statsPending)return;
  if(waiting)supportPending=true;else statsPending=true;
  JsonObject payload=new JsonObject();payload.addProperty("name",name);
  try{new RestActionImpl<JsonObject>(bridge.attached,Route.patch("channels/{channel_id}").compile(id),DataObject.fromJson(payload.toString()),(response,request)->JsonParser.parseString(response.getObject().toString()).getAsJsonObject()).queue(ok->{
    if(waiting)supportPending=false;else{statsPending=false;if(ok.has("name")&&name.equals(SmpDiscordLayout.name(ok)))confirmCounter(id,name);}
   },error->{if(waiting)supportPending=false;else statsPending=false;accessWarning((waiting?"Wartekanal ":"Online-Zähler ")+id,error);});}
  catch(RuntimeException ex){if(waiting)supportPending=false;else statsPending=false;throw ex;}
 }
 JsonObject ownedVoice(String id){
  if(!bridge.guildId.equals(DiscordAddon.SMP_GUILD)||!id.matches("[0-9]{15,22}"))return null;
  // The guild channel list validates ownership even if the JDA cache lacks a
  // hidden channel or GET /channels has no guild_id in its response.
  JsonObject channel=SmpDiscordLayout.byId(layout.fetch(),id);
  return channel!=null&&SmpDiscordLayout.type(channel)==2?channel:null;
 }
 String waitingId(){
  String id=layout.remembered("waiting");if(!id.isBlank()&&ownedVoice(id)!=null)return id;
  JsonArray all=layout.fetch();String category=layout.remembered("category-support");
  if(category.isBlank()||SmpDiscordLayout.byId(all,category)==null){JsonObject c=SmpDiscordLayout.unique(all,"🎫 Ticket-Support",4,"",true);if(c!=null)category=SmpDiscordLayout.id(c);}
  if(category.isBlank())return "";
  JsonObject c=SmpDiscordLayout.uniqueDynamic(all,category,false);if(c==null)return "";
  id=SmpDiscordLayout.id(c);layout.remember("waiting",id);return id;
 }
 static JsonArray supportRights(JsonArray old,String guild,String verified,String bot,Set<String> team,Set<String> managed,boolean open){
  JsonArray next=old==null?new JsonArray():old.deepCopy();
  long voice=SmpDiscordLayout.VIEW|SmpDiscordLayout.CONNECT|SmpDiscordLayout.SPEAK;
  merge(next,guild,0,0,SmpDiscordLayout.VIEW|SmpDiscordLayout.CONNECT|SmpDiscordLayout.SPEAK);
  merge(next,bot,1,voice|github.scarsz.discordsrv.dependencies.jda.api.Permission.MANAGE_CHANNEL.getRawValue(),0);
  // Remove contradictory voice rules for managed player ranks only. Preserve unrelated moderation overrides.
  // Verification remains mandatory; all linked members may join while open.
  for(JsonElement entry:next){JsonObject o=entry.getAsJsonObject();String holder=o.get("id").getAsString();
   if(holder.equals(guild)||holder.equals(verified)||holder.equals(bot)||team.contains(holder)||o.get("type").getAsInt()!=0||!managed.contains(holder))continue;
   long allow=DiscordGate650.bits(o,"allow")&~(SmpDiscordLayout.CONNECT|SmpDiscordLayout.SPEAK);
   long deny=DiscordGate650.bits(o,"deny")&~(SmpDiscordLayout.CONNECT|SmpDiscordLayout.SPEAK);
   o.addProperty("allow",Long.toUnsignedString(allow));o.addProperty("deny",Long.toUnsignedString(deny));
  }
  merge(next,verified,0,open?voice:SmpDiscordLayout.VIEW,open?0:SmpDiscordLayout.CONNECT|SmpDiscordLayout.SPEAK);
  for(String rank:team)merge(next,rank,0,voice,0);
  return next;
 }
 void supportHours(){
  String id=waitingId();if(id.isBlank())return;
  JsonObject channel=ownedVoice(id);if(channel==null)return;
  boolean open=SmpSupportHours.open(java.time.ZonedDateTime.now());JsonArray old=channel.getAsJsonArray("permission_overwrites");
  JsonArray next=supportRights(old,bridge.guildId,bridge.verifiedId,bridge.guild.getSelfMember().getId(),bridge.teamIds,new HashSet<>(bridge.roles.values()),open);
  String name=SmpSupportHours.name(open);JsonObject payload=new JsonObject();
  if(!SmpDiscordLayout.comparable(old).equals(SmpDiscordLayout.comparable(next)))payload.add("permission_overwrites",next);
  if(!payload.entrySet().isEmpty())rest(Route.patch("channels/{channel_id}"),payload,id);
  if(!name.equals(channel.get("name").getAsString()))renameVoice(id,name,true);
 }
 static String escape(String text){return text.replace("\\","\\\\").replace("*","\\*").replace("_","\\_").replace("~","\\~").replace("`","\\`").replace("@","＠").replace("\n"," "); }
 void team() throws Exception{
  String id=Discord640.config.getString("team-overview.channel-id","");if(id.isBlank())return;TextChannel c=bridge.guild.getTextChannelById(id);if(c==null){bridge.warn("SMP Serverteam: Kanal fehlt im Bot-Cache.");return;}
  if(!bridge.guild.getSelfMember().hasPermission(c,github.scarsz.discordsrv.dependencies.jda.api.Permission.VIEW_CHANNEL,github.scarsz.discordsrv.dependencies.jda.api.Permission.MESSAGE_READ,github.scarsz.discordsrv.dependencies.jda.api.Permission.MESSAGE_WRITE)){
   JsonObject raw=rest(Route.get("channels/{channel_id}"),null,id);
   if(!raw.has("guild_id")||!bridge.guildId.equals(raw.get("guild_id").getAsString()))return;
   JsonArray rights=raw.getAsJsonArray("permission_overwrites");if(rights==null)rights=new JsonArray();else rights=rights.deepCopy();
   DiscordCommunity644.merge(rights,bridge.guild.getSelfMember().getId(),1,SmpDiscordLayout.VIEW|SmpDiscordLayout.WRITE|SmpDiscordLayout.HISTORY|SmpDiscordLayout.EMBED|github.scarsz.discordsrv.dependencies.jda.api.Permission.MESSAGE_MANAGE.getRawValue(),0);
   JsonObject update=new JsonObject();update.add("permission_overwrites",rights);rest(Route.patch("channels/{channel_id}"),update,id);return;
  }
  List<SmpTeamFormat.Row> rows=new ArrayList<>();
  for(var l:bridge.links.entrySet()){
   String rank=bridge.state.getString("ranks."+l.getKey(),"spieler");if(!SmpTeamFormat.RANKS.contains(rank))continue;
   Member m;try{m=bridge.member(l.getValue());}catch(Exception ex){bridge.warn("SMP Serverteam: Mitglied konnte nicht gelesen werden ("+DiscordSync647.error(ex)+").");continue;}String rid=bridge.roles.get(rank);
   if(m==null||rid==null||m.getUser().isBot()||m.getRoles().stream().noneMatch(r->r.getId().equals(rid)))continue;
   String n=Discord640.nameCache.getOrDefault(l.getKey(),bridge.state.getString("names646."+l.getKey(),""));
   if(!n.isBlank())rows.add(new SmpTeamFormat.Row(rank,n,l.getValue()));
  }
  List<String> pages=SmpTeamFormat.pages(rows);
  List<String> old=new ArrayList<>(bridge.state.getStringList("team.messages"));List<String> kept=new ArrayList<>();
  for(int i=0;i<pages.size();i++){Message m=null;if(i<old.size())try{m=c.retrieveMessageById(old.get(i)).complete();}catch(ErrorResponseException e){if(e.getErrorResponse()!=ErrorResponse.UNKNOWN_MESSAGE)throw e;}if(m!=null&&!m.getAuthor().getId().equals(bridge.guild.getSelfMember().getId()))throw new IllegalStateException("Teamnachricht gehört fremdem Nutzer");if(m==null)m=c.sendMessage(pages.get(i)).allowedMentions(List.of()).complete();else if(!m.getContentRaw().equals(pages.get(i)))m.editMessage(pages.get(i)).allowedMentions(List.of()).complete();kept.add(m.getId());List<String> tracked=new ArrayList<>(kept);if(old.size()>i+1)tracked.addAll(old.subList(i+1,old.size()));bridge.state.set("team.messages",tracked);bridge.save();}
  for(int i=kept.size();i<old.size();i++)try{Message m=c.retrieveMessageById(old.get(i)).complete();if(m.getAuthor().getId().equals(bridge.guild.getSelfMember().getId()))m.delete().complete();}catch(ErrorResponseException e){if(e.getErrorResponse()!=ErrorResponse.UNKNOWN_MESSAGE)throw e;}
  if(!old.equals(kept)){bridge.state.set("team.messages",kept);bridge.save();}
 }
 JsonObject rest(Route route,JsonObject payload,String... params){return new RestActionImpl<JsonObject>(bridge.attached,route.compile(params),payload==null?null:DataObject.fromJson(payload.toString()),(response,request)->JsonParser.parseString(response.getObject().toString()).getAsJsonObject()).complete();}
 static JsonObject allow(String id,int type,long a,long d){JsonObject o=new JsonObject();o.addProperty("id",id);o.addProperty("type",type);o.addProperty("allow",Long.toUnsignedString(a));o.addProperty("deny",Long.toUnsignedString(d));return o;}
 static void merge(JsonArray arr,String id,int type,long a,long d){for(JsonElement value:arr){JsonObject o=value.getAsJsonObject();if(o.get("id").getAsString().equals(id)&&o.get("type").getAsInt()==type){long oa=Long.parseUnsignedLong(o.get("allow").getAsString()),od=Long.parseUnsignedLong(o.get("deny").getAsString());var n=DiscordAccess642.override(oa,od,a,d);o.addProperty("allow",Long.toUnsignedString(n.allow()));o.addProperty("deny",Long.toUnsignedString(n.deny()));return;}}arr.add(allow(id,type,a,d));}
}
