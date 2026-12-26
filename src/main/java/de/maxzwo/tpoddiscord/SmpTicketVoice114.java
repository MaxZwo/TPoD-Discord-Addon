package de.maxzwo.tpoddiscord;

import com.google.gson.*;
import java.util.*;
import github.scarsz.discordsrv.dependencies.jda.api.Permission;
import github.scarsz.discordsrv.dependencies.jda.api.entities.TextChannel;

/** Native voice creation avoids stale JDA cache and confirms actual Discord permissions. */
final class SmpTicketVoice114 {
 final DiscordBridge640 b;
 SmpTicketVoice114(DiscordBridge640 b){this.b=b;}
 static final long VIEW=Permission.VIEW_CHANNEL.getRawValue(),CONNECT=Permission.VOICE_CONNECT.getRawValue(),SPEAK=Permission.VOICE_SPEAK.getRawValue(),BASIC=VIEW|CONNECT|SPEAK;
 static String name(long number){return "Ticket #"+number;}
 static JsonArray rights(String guild,String bot,String owner,Set<String> team){
  JsonArray a=new JsonArray();
  a.add(DiscordCommunity644.allow(guild,0,0,BASIC));
  for(String role:new TreeSet<>(team))a.add(DiscordCommunity644.allow(role,0,BASIC,0));
  a.add(DiscordCommunity644.allow(bot,1,BASIC|Permission.MANAGE_CHANNEL.getRawValue(),0));
  if(!owner.equals(bot))a.add(DiscordCommunity644.allow(owner,1,BASIC,0));
  return a;
 }
 static boolean identity(JsonObject c,String id,long no,Set<String> parents){
  return c!=null&&id.equals(SmpDiscordLayout.id(c))&&SmpDiscordLayout.type(c)==2
   &&name(no).equals(SmpDiscordLayout.name(c))&&parents.contains(SmpDiscordLayout.parent(c));
 }
 static boolean ownerCanJoin(JsonObject c,String owner){
  JsonArray a=c.getAsJsonArray("permission_overwrites");if(a==null)return false;
  for(JsonElement e:a){JsonObject o=e.getAsJsonObject();if(owner.equals(SmpDiscordForums.field(o,"id"))&&SmpDiscordForums.number(o,"type")==1)return (DiscordGate650.bits(o,"allow")&BASIC)==BASIC&&(DiscordGate650.bits(o,"deny")&BASIC)==0;}
  return false;
 }
 DiscordApi112 api(){return DiscordApi112.connect(b.attached);}
 String open(TextChannel text,String k)throws Exception{
  if(!b.tickets.managed(text,k)||b.state.getBoolean(k+".closed"))throw new IllegalStateException("Ticket nicht aktiv");
  String owner=b.state.getString(k+".owner",""),tid=text.getId();long no=b.state.getLong(k+".number");
  if(b.manager().getUuid(owner)==null||b.member(owner)==null)throw new IllegalStateException("Ticket-Ersteller nicht verifiziert oder nicht mehr auf dem Discord");
  var addon=DiscordAddon.instance;String vk="tickets."+tid;String stored=addon.voiceState.getString(vk+".voice","");
  var parent=b.tickets.activeCategory();if(parent==null)throw new IllegalStateException("Ticket-Support-Kategorie fehlt");
  String parentId=parent.getId();Set<String> parents=new HashSet<>(List.of(parentId,b.ticketCategoryId));
  String oldParent=addon.voiceState.getString(vk+".category","");if(!oldParent.isBlank())parents.add(oldParent);
  DiscordApi112 api=api();JsonArray channels=api.channels();JsonObject current=SmpDiscordLayout.byId(channels,stored);
  if(current!=null&&!identity(current,stored,no,parents))throw new IllegalStateException("Gespeicherter Ticket-Voice wurde extern geändert.");
  JsonArray permissions=rights(b.guildId,b.guild.getSelfMember().getId(),owner,b.ticketTeamIds());
  JsonObject update=new JsonObject();update.addProperty("parent_id",parentId);update.add("permission_overwrites",permissions);
  // Discord sorts text and voice separately. Put this voice before the support waiting channel.
  JsonObject wait=SmpDiscordLayout.byId(channels,b.community.layout.remembered("waiting"));
  JsonObject textRaw=SmpDiscordLayout.byId(channels,text.getId());
  int position=wait!=null&&parentId.equals(SmpDiscordLayout.parent(wait))?SmpDiscordForums.number(wait,"position"):textRaw==null?0:SmpDiscordForums.number(textRaw,"position")+1;
  if(current==null){
   // A previous request may have created a voice before a transport failure. Recover ONLY
   // a unique exact ticket channel with the precise private permissions we would create.
   List<JsonObject> matches=new ArrayList<>();
   for(JsonElement e:channels){JsonObject o=e.getAsJsonObject();if(SmpDiscordLayout.type(o)==2&&name(no).equals(SmpDiscordLayout.name(o))&&parents.contains(SmpDiscordLayout.parent(o)))matches.add(o);}
   if(matches.size()==1&&SmpDiscordLayout.comparable(matches.getFirst().getAsJsonArray("permission_overwrites")).equals(SmpDiscordLayout.comparable(permissions)))current=matches.getFirst();
   else if(!matches.isEmpty())throw new IllegalStateException("Nicht zugeordneter Ticket-Sprachkanal vorhanden; bitte alten Kanal prüfen.");
  }
  if(current==null){update.addProperty("name",name(no));update.addProperty("type",2);update.addProperty("position",position);current=api.create(update);}
  else if(!parentId.equals(SmpDiscordLayout.parent(current))||!SmpDiscordLayout.comparable(current.getAsJsonArray("permission_overwrites")).equals(SmpDiscordLayout.comparable(permissions)))current=api.patchChannel(SmpDiscordLayout.id(current),update);
  String id=SmpDiscordLayout.id(current);
  if(!identity(current,id,no,Set.of(parentId))||!ownerCanJoin(current,owner)||!SmpDiscordLayout.comparable(current.getAsJsonArray("permission_overwrites")).equals(SmpDiscordLayout.comparable(permissions)))throw new IllegalStateException("Discord hat die privaten Voice-Rechte noch nicht bestätigt.");
  addon.voiceState.set(vk+".voice",id);addon.voiceState.set(vk+".category",parentId);addon.saveVoice();
  b.state.set(k+".voice-open",true);b.state.set(k+".voice114-confirmed",true);b.save();
  // A single position PATCH can leave equal positions and Discord sorts ties by ID.
  // Read the current voice list and explicitly place tracked ticket voices before waiting.
  try{reorder();}catch(Exception ex){b.warn("Ticket-Voice Reihenfolge: "+SmpDiscordLayout.diagnostic(ex));}
  return id;
 }
 static JsonArray orderPlan(JsonArray channels,String parent,String waiting,Set<String> tracked){
  List<JsonObject> current=new ArrayList<>();
  for(JsonElement e:channels){JsonObject c=e.getAsJsonObject();if(SmpDiscordLayout.type(c)==2&&parent.equals(SmpDiscordLayout.parent(c)))current.add(c);}
  current.sort(Comparator.comparingInt((JsonObject c)->SmpDiscordForums.number(c,"position")).thenComparing(c->new java.math.BigInteger(SmpDiscordLayout.id(c))));
  List<String> old=current.stream().map(SmpDiscordLayout::id).toList();
  if(!old.contains(waiting))return new JsonArray();
  List<String> ticket=old.stream().filter(tracked::contains).filter(id->!id.equals(waiting)).toList();
  if(ticket.isEmpty())return new JsonArray();
  List<String> desired=new ArrayList<>(old);desired.removeAll(ticket);desired.addAll(desired.indexOf(waiting),ticket);
  if(desired.equals(old))return new JsonArray();
  // Assign strictly increasing positions to the entire local voice group. Other categories,
  // text channels, permission overwrites and parent assignments are not modified.
  int base=current.stream().mapToInt(c->SmpDiscordForums.number(c,"position")).min().orElse(0);
  JsonArray out=new JsonArray();for(int i=0;i<desired.size();i++){JsonObject row=new JsonObject();row.addProperty("id",desired.get(i));row.addProperty("position",base+i);out.add(row);}
  return out;
 }
 void reorder(){
  var parent=b.tickets.activeCategory();if(parent==null)return;
  String parentId=parent.getId(),waiting=b.community.layout.remembered("waiting");
  var records=b.state.getConfigurationSection("tickets");if(records==null)return;
  Map<String,Long> tracked=new HashMap<>();
  for(String tid:records.getKeys(false)){String k=SmpTickets113.key(tid);if(b.state.getBoolean(k+".closed")||!b.state.getBoolean(k+".voice-open"))continue;
   String id=DiscordAddon.instance.voiceState.getString("tickets."+tid+".voice","");if(!id.isBlank())tracked.put(id,b.state.getLong(k+".number"));
  }
  if(tracked.isEmpty())return;
  DiscordApi112 api=api();JsonArray channels=api.channels();
  if(SmpDiscordLayout.byId(channels,waiting)==null||!parentId.equals(SmpDiscordLayout.parent(SmpDiscordLayout.byId(channels,waiting)))){
   JsonObject w=SmpDiscordLayout.uniqueDynamic(channels,parentId,false);if(w==null)return;waiting=SmpDiscordLayout.id(w);
  }
  Set<String> valid=new HashSet<>();for(var e:tracked.entrySet())if(identity(SmpDiscordLayout.byId(channels,e.getKey()),e.getKey(),e.getValue(),Set.of(parentId)))valid.add(e.getKey());
  JsonArray plan=orderPlan(channels,parentId,waiting,valid);if(!plan.isEmpty())api.order(plan);
 }
 void close(String textId)throws Exception{
  var addon=DiscordAddon.instance;String vk="tickets."+textId,stored=addon.voiceState.getString(vk+".voice","");
  if(stored.isBlank())return;
  String k=SmpTickets113.key(textId);if(!b.state.getBoolean(k+".closed"))return;
  long no=b.state.getLong(k+".number");String parent=addon.voiceState.getString(vk+".category","");
  DiscordApi112 api=api();JsonObject c=SmpDiscordLayout.byId(api.channels(),stored);
  if(c!=null){if(!identity(c,stored,no,Set.of(parent)))throw new IllegalStateException("Ticket-Voice extern verschoben/umbenannt; nicht gelöscht.");api.deleteChannel(stored);}
  addon.voiceState.set(vk,null);addon.saveVoice();
 }
}
