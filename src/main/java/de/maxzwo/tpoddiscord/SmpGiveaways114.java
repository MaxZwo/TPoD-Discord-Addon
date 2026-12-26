package de.maxzwo.tpoddiscord;

import java.util.*;
import java.util.regex.*;
import java.security.SecureRandom;
import com.google.gson.*;
import github.scarsz.discordsrv.dependencies.jda.api.EmbedBuilder;
import github.scarsz.discordsrv.dependencies.jda.api.entities.*;
import github.scarsz.discordsrv.dependencies.jda.api.interactions.components.Button;
import github.scarsz.discordsrv.dependencies.jda.api.interactions.commands.build.CommandData;
import github.scarsz.discordsrv.dependencies.jda.api.exceptions.ErrorResponseException;
import github.scarsz.discordsrv.dependencies.jda.api.requests.ErrorResponse;

/** Native SMP giveaway posts, with persisted unique entries and a one-time random draw. */
final class SmpGiveaways114 {
 static final String CHANNEL_ID="1585665979302543393",CREATE="tpod:giveaway:create115",MODAL="tpod:giveaway:form115:",PANEL="giveaway-panel115";
 static final String ROOT="giveaways114",JOIN="tpod:giveaway:join114",SUMMARY="tpod:giveaway:summary114";
 static final SecureRandom RANDOM=new SecureRandom();
 static final Pattern DURATION=Pattern.compile("([1-9][0-9]{0,7})([smhd])");
 final DiscordBridge640 b;long nextCommand,nextRefresh,nextPanel,nextCleanup;boolean commandReady,panelCleaned;
 final DiscordPanels641.Sessions forms=new DiscordPanels641.Sessions();volatile String panelId="";
 SmpGiveaways114(DiscordBridge640 b){this.b=b;}
 static long duration(String value){
  Matcher m=DURATION.matcher(value==null?"":value.strip().toLowerCase(Locale.ROOT));
  if(!m.matches())throw new IllegalArgumentException("Dauer: z. B. 30m, 24h oder 7d.");
  long n=Long.parseLong(m.group(1)),unit=switch(m.group(2)){case "s"->1000L;case "m"->60000L;case "h"->3600000L;default->86400000L;};
  long ms=n*unit;if(ms<10000L||ms>30L*86400000L)throw new IllegalArgumentException("Dauer: 10 Sekunden bis 30 Tage.");return ms;
 }
 static List<String> distinct(Collection<String> ids){return ids.stream().filter(x->x!=null&&x.matches("[0-9]{15,22}")).distinct().toList();}
 static List<String> choose(Collection<String> ids,int count,Random random){
  List<String> pool=new ArrayList<>(distinct(ids));Collections.shuffle(pool,random);return new ArrayList<>(pool.subList(0,Math.min(Math.max(0,count),pool.size())));
 }
 static boolean ended(long end,long now){return end>0&&now>=end;}
 String key(String id){return ROOT+"."+id;}
 boolean admin(Member m){if(m==null||m.getUser().isBot())return false;return m.getRoles().stream().anyMatch(r->r.getId().equals(b.roles.get("admin"))||r.getId().equals(b.roles.get("inhaber")));}
 boolean entrant(Member m){return m!=null&&!m.getUser().isBot()&&b.manager().getUuid(m.getId())!=null&&m.getRoles().stream().anyMatch(r->r.getId().equals(b.verifiedId));}
 TextChannel channel(){return b.guild.getTextChannelById(CHANNEL_ID);}
 static Button createButton(boolean ready){return Button.primary(CREATE,"Giveaway erstellen").withEmoji(Emoji.fromUnicode("🎉")).withDisabled(!ready);}
 static MessageEmbed panelEmbed(){return new EmbedBuilder().setColor(0x5865F2).setTitle("🎉 TPoD SMP Giveaways")
  .setDescription("Hier findest du unsere aktuellen Verlosungen. Sobald ein Giveaway gestartet wurde, kannst du über den Teilnahme-Button mitmachen.\n\nAdmins und Inhaber können über den Button unten eine neue Verlosung erstellen.").build();}
 static boolean panelIdentity(String author,String bot,Collection<String> buttons){return bot!=null&&bot.equals(author)&&buttons.contains(CREATE);}
 boolean isPanel(Message m){return panelIdentity(m.getAuthor().getId(),b.guild.getSelfMember().getId(),m.getActionRows().stream().flatMap(row->row.getButtons().stream()).map(Button::getId).toList());}
 void removePanel(){
  long now=System.currentTimeMillis();if(panelCleaned||now<nextCleanup)return;nextCleanup=now+60000;
  TextChannel c=channel();if(c==null)return;
  try{
   String key=PANEL+".message",id=b.state.getString(key,"");
   Map<String,Message> panels=new LinkedHashMap<>();
   if(!id.isBlank())try{Message m=c.retrieveMessageById(id).complete();if(isPanel(m))panels.put(m.getId(),m);}
   catch(ErrorResponseException ex){if(ex.getErrorResponse()!=ErrorResponse.UNKNOWN_MESSAGE)throw ex;}
   // The old panel could have been sent without saving its ID. Never delete posts or foreign messages.
   for(Message m:c.getHistory().retrievePast(30).complete())if(isPanel(m))panels.put(m.getId(),m);
   for(Message m:panels.values())try{m.delete().complete();}catch(ErrorResponseException ex){if(ex.getErrorResponse()!=ErrorResponse.UNKNOWN_MESSAGE)throw ex;}
   if(!id.isBlank()||!panels.isEmpty()){b.state.set(key,null);b.state.set(PANEL+".hash",null);b.save();}
   panelId="";panelCleaned=true;
  }catch(Exception ex){b.gate.notice("giveaway-panel-cleanup:"+SmpDiscordLayout.diagnostic(ex),"SMP Giveaway: Altes Erstellungs-Panel konnte nicht entfernt werden: "+SmpDiscordLayout.diagnostic(ex));}
 }
 void panel(){
  long now=System.currentTimeMillis();if(now<nextPanel)return;nextPanel=now+60000;
  TextChannel c=channel();if(c==null){b.gate.notice("giveaway-channel115","SMP Giveaway: Zugeordneter Kanal "+CHANNEL_ID+" ist nicht im Bot-Cache sichtbar.");return;}
  try{
   String key=PANEL+".message",id=b.state.getString(key,"");Message existing=null;
   if(!id.isBlank())try{existing=c.retrieveMessageById(id).complete();}
   catch(ErrorResponseException ex){if(ex.getErrorResponse()!=ErrorResponse.UNKNOWN_MESSAGE)throw ex;}
   if(existing!=null&&!isPanel(existing))existing=null;
   if(existing==null){
    // If a server stopped between sending and saving, reuse the exact bot panel.
    for(Message m:c.getHistory().retrievePast(30).complete())if(isPanel(m)){existing=m;break;}
   }
   String hash=Integer.toHexString(Objects.hash(panelEmbed().toData().toString(),b.panels.formsReady));String old=b.state.getString(PANEL+".hash","");
   if(existing==null||!hash.equals(old)){
    var a=existing==null?c.sendMessageEmbeds(panelEmbed()):existing.editMessageEmbeds(panelEmbed());
    existing=a.allowedMentions(List.of()).setActionRow(createButton(b.panels.formsReady)).complete();
   }
   panelId=existing.getId();panelCleaned=false;nextCleanup=0;if(!panelId.equals(id)||!hash.equals(old)){b.state.set(key,panelId);b.state.set(PANEL+".hash",hash);b.save();}
  }catch(Exception ex){b.gate.notice("giveaway-panel115:"+SmpDiscordLayout.diagnostic(ex),"SMP Giveaway-Panel: "+SmpDiscordLayout.diagnostic(ex));}
 }
 static JsonObject row(String id,String label,String placeholder,int style,int max,boolean required){
  JsonObject input=new JsonObject();input.addProperty("type",4);input.addProperty("custom_id",id);input.addProperty("label",label);input.addProperty("placeholder",placeholder);input.addProperty("style",style);input.addProperty("max_length",max);input.addProperty("required",required);JsonArray fields=new JsonArray();fields.add(input);JsonObject row=new JsonObject();row.addProperty("type",1);row.add("components",fields);return row;
 }
 static JsonObject modal(String nonce){
  JsonArray rows=new JsonArray();rows.add(row("preis","Preis","z. B. 64 Diamanten",1,200,true));rows.add(row("dauer","Dauer","z. B. 30m, 24h oder 7d",1,10,true));rows.add(row("gewinner","Gewinneranzahl","1–20",1,2,true));rows.add(row("beschreibung","Beschreibung (optional)","Infos zum Gewinn",2,2000,false));
  JsonObject data=new JsonObject();data.addProperty("custom_id",MODAL+nonce);data.addProperty("title","Giveaway erstellen");data.add("components",rows);JsonObject out=new JsonObject();out.addProperty("type",9);out.add("data",data);return out;
 }
 static Map<String,String> modalValues(JsonElement e){
  Map<String,String> out=new HashMap<>();collectModal(e,out);return out;
 }
 static void collectModal(JsonElement e,Map<String,String> out){
  if(e==null||e.isJsonNull())return;
  if(e.isJsonArray()){for(JsonElement item:e.getAsJsonArray())collectModal(item,out);return;}
  if(!e.isJsonObject())return;JsonObject o=e.getAsJsonObject();
  if(o.has("custom_id")&&o.has("value")&&o.get("value").isJsonPrimitive()){String key=o.get("custom_id").getAsString();if(Set.of("preis","dauer","gewinner","beschreibung").contains(key))out.put(key,o.get("value").getAsString());}
  if(o.has("components"))collectModal(o.get("components"),out);if(o.has("component"))collectModal(o.get("component"),out);
 }
 boolean eventAdmin(JsonObject event){
  JsonArray roles=event.getAsJsonObject("member").getAsJsonArray("roles");if(roles==null)return false;
  for(JsonElement role:roles)if(role.getAsString().equals(b.roles.get("admin"))||role.getAsString().equals(b.roles.get("inhaber")))return true;
  return false;
 }
 void submitStart(JsonObject event,String user,Map<String,String> args){
  b.panels.callback(event,DiscordPanels641.response(5,null),()->b.submit(()->{try{
   Member m=b.guild.retrieveMemberById(user).complete();b.panels.finish(event,start(m,args));
  }catch(IllegalArgumentException ex){b.panels.finish(event,ex.getMessage());}catch(Exception ex){b.panels.finish(event,"Giveaway konnte nicht erstellt werden.");b.warn("SMP Giveaway: "+SmpDiscordLayout.diagnostic(ex));}}));
 }
 static CommandData command(){return new CommandData("giveaway","Öffne das Giveaway-Erstellungsformular");}
 static JsonObject commandSchema(){
  JsonObject data=new JsonObject();data.addProperty("type",1);data.addProperty("name","giveaway");data.addProperty("description","Öffne das Giveaway-Erstellungsformular");data.add("options",new JsonArray());return data;
 }
 static boolean commandMatches(JsonElement e){
  if(e==null||!e.isJsonObject())return false;
  JsonObject c=e.getAsJsonObject();return "giveaway".equals(SmpDiscordForums.field(c,"name"))&&c.has("type")&&c.get("type").getAsInt()==1
    &&(!c.has("options")||(c.get("options").isJsonArray()&&c.getAsJsonArray("options").size()==0));
 }
 void register(){
  long now=System.currentTimeMillis();if(now<nextCommand||!b.panels.formsReady)return;nextCommand=now+60000;
  try{
   DiscordApi112 api=DiscordApi112.connect(b.attached);String app=b.guild.getSelfMember().getId();
   JsonArray commands=api.commands(app);
   if(commands.asList().stream().anyMatch(SmpGiveaways114::commandMatches)){commandReady=true;return;}
   commandReady=false;
   // Same guild command name is upserted, migrating the previous options to a plain slash command.
   commandReady=commandMatches(api.upsertCommand(app,commandSchema()));
   if(!commandReady)throw new IllegalStateException("Discord hat den /giveaway-Befehl nicht bestätigt");
   Discord640.plugin.getLogger().info("SMP Giveaway: /giveaway öffnet das Erstellungsformular.");
  }catch(Exception ex){b.gate.notice("giveaway-command:"+DiscordSync647.error(ex),"SMP Giveaway Slash-Command: "+SmpDiscordLayout.diagnostic(ex));}
 }
 void openForm(JsonObject e,String user,String channel){
  if(!eventAdmin(e)){b.panels.callback(e,DiscordPanels641.response(4,"Nur Admins und Inhaber können Giveaways erstellen."),null);return;}
  String nonce=forms.issue(user,b.guildId,channel,System.currentTimeMillis());b.panels.callback(e,modal(nonce),null);
 }
 boolean event(JsonObject e,JsonObject data,String id,String user,String channel,int type){
  if(type==2&&"giveaway".equals(SmpDiscordForums.field(data,"name"))){openForm(e,user,channel);return true;}
  if(type==3&&CREATE.equals(id)){
   if(!CHANNEL_ID.equals(channel)||!e.has("message")||!panelId.equals(e.getAsJsonObject("message").get("id").getAsString())||!b.guild.getSelfMember().getId().equals(e.getAsJsonObject("message").getAsJsonObject("author").get("id").getAsString()))return true;
   openForm(e,user,channel);return true;
  }
  if(type==5&&id.startsWith(MODAL)){
   if(!forms.take(id.substring(MODAL.length()),user,b.guildId,channel,System.currentTimeMillis())){b.panels.callback(e,DiscordPanels641.response(4,"Das Formular ist abgelaufen. Öffne es erneut."),null);return true;}
   submitStart(e,user,modalValues(data));return true;
  }
  if(type==3&&(JOIN.equals(id)||SUMMARY.equals(id))&&e.has("message")&&b.guild.getSelfMember().getId().equals(e.getAsJsonObject("message").getAsJsonObject("author").get("id").getAsString())){
   String message=e.getAsJsonObject("message").get("id").getAsString();
   b.panels.callback(e,DiscordPanels641.response(5,null),()->b.submit(()->{try{
    Member m=b.guild.retrieveMemberById(user).complete();b.panels.finish(e,SUMMARY.equals(id)?summary(channel,message):toggle(m,channel,message));
   }catch(Exception ex){b.panels.finish(e,"Teilnahme konnte nicht verarbeitet werden. Bitte versuche es erneut.");b.warn("SMP Giveaway Teilnahme: "+SmpDiscordLayout.diagnostic(ex));}}));return true;
  }
  return false;
 }
 static String bounded(String text,int max,String label){
  String t=text==null?"":text.strip();if(t.length()>max)throw new IllegalArgumentException(label+" darf höchstens "+max+" Zeichen lang sein.");return t;
 }
 String start(Member host,Map<String,String> args){
  if(!admin(host))return "Giveaways können nur Admins und Inhaber erstellen.";
  TextChannel c=channel();if(c==null)return "Der Giveaway-Kanal wurde noch nicht eingerichtet.";
  String title=bounded(args.get("preis"),200,"Preis"),description=bounded(args.get("beschreibung"),2000,"Beschreibung");
  if(title.isBlank())return "Bitte gib einen Preis an.";
  int winners;try{winners=Integer.parseInt(args.getOrDefault("gewinner",""));}catch(NumberFormatException ex){return "Bitte gib eine gültige Gewinneranzahl ein.";}
  if(winners<1||winners>20)return "Die Gewinneranzahl muss zwischen 1 und 20 liegen.";
  long end=System.currentTimeMillis()+duration(args.get("dauer"));
  Message msg=c.sendMessageEmbeds(embed(title,description,host.getId(),end,winners,0,false,List.of())).allowedMentions(List.of()).setActionRow(join()).complete();
  String k=key(msg.getId());b.state.set(k+".channel",c.getId());b.state.set(k+".title",title);b.state.set(k+".description",description);b.state.set(k+".host",host.getId());b.state.set(k+".end",end);b.state.set(k+".count",winners);b.state.set(k+".entries",List.of());b.state.set(k+".closed",false);b.state.set(k+".dirty",false);b.save();
  return "Giveaway erstellt: "+msg.getJumpUrl();
 }
 String summary(String channel,String message){String k=key(message);if(!channel.equals(b.state.getString(k+".channel",""))||!b.state.getBoolean(k+".closed"))return "Diese Übersicht ist nicht verfügbar.";return "**"+b.state.getString(k+".title","Giveaway")+"**\n**Beendet:** <t:"+(b.state.getLong(k+".end")/1000)+":f>\n**Teilnahmen:** "+distinct(b.state.getStringList(k+".entries")).size()+"\n**Gewinner:** "+mentions(b.state.getStringList(k+".winners"));}
 static Button summaryButton(){return Button.secondary(SUMMARY,"Giveaway-Übersicht");}
 static Button join(){return Button.success(JOIN,"Teilnehmen / Austreten").withEmoji(Emoji.fromUnicode("🎉"));}
 static String mentions(List<String> users){return users.isEmpty()?"Keine Teilnehmer":String.join(", ",users.stream().map(u->"<@"+u+">").toList());}
 static MessageEmbed embed(String title,String desc,String host,long end,int winnerCount,int entries,boolean closed,List<String> winners){
  long time=end/1000;String body=(desc.isBlank()?"":desc+"\n\n")
    +(closed?"**Beendet:** ":"**Endet:** ")+"<t:"+time+":R> (<t:"+time+":f>)\n"
    +"**Veranstalter:** <@"+host+">\n**Teilnahmen:** "+entries+"\n"
    +(closed?"**Gewinner:** "+mentions(winners):"**Gewinneranzahl:** "+winnerCount);
  return new EmbedBuilder().setColor(closed?0xF5C542:0x5865F2).setTitle(title).setDescription(body).setFooter(closed?"TPoD SMP • Giveaway beendet":"TPoD SMP • Giveaway").setTimestamp(java.time.Instant.ofEpochMilli(end)).build();
 }
 String toggle(Member m,String channel,String message){
  String k=key(message);if(!channel.equals(b.state.getString(k+".channel","")))return "Dieses Giveaway ist nicht mehr gültig.";
  if(b.state.getBoolean(k+".closed")||ended(b.state.getLong(k+".end"),System.currentTimeMillis()))return "Dieses Giveaway ist bereits beendet.";
  if(!entrant(m))return "Du musst auf TPoD SMP verifiziert sein, um teilzunehmen.";
  List<String> ids=new ArrayList<>(distinct(b.state.getStringList(k+".entries")));
  boolean removed=ids.remove(m.getId());if(!removed)ids.add(m.getId());
  b.state.set(k+".entries",ids);b.state.set(k+".dirty",true);b.save();
  try{publish(message,k);}catch(Exception ex){b.warn("SMP Giveaway Zähler: "+SmpDiscordLayout.diagnostic(ex));} // durable state is retried by refresh
  return removed?"Du hast deine Teilnahme zurückgezogen.":"Du nimmst jetzt am Giveaway teil! Viel Glück 🎉";
 }
 void draw(String k){
  if(b.state.getBoolean(k+".closed"))return;
  List<String> entrants=distinct(b.state.getStringList(k+".entries"));
  List<String> pool=new ArrayList<>(entrants.stream().filter(id->b.manager().getUuid(id)!=null).toList());
  Collections.shuffle(pool,RANDOM);
  List<String> selected=new ArrayList<>();int n=b.state.getInt(k+".count",1);
  // Only still-linked guild members can win. Check candidates, not the entire guild.
  for(String id:pool){if(selected.size()>=n)break;Member candidate=b.member(id);if(entrant(candidate))selected.add(id);}
  b.state.set(k+".winners",selected);b.state.set(k+".closed",true);b.state.set(k+".dirty",true);b.save();
 }
 void publish(String id,String k){
  String cid=b.state.getString(k+".channel","");TextChannel c=b.guild.getTextChannelById(cid);if(c==null)return;
  Message msg;
  try{msg=c.retrieveMessageById(id).complete();}
  catch(ErrorResponseException ex){if(ex.getErrorResponse()==ErrorResponse.UNKNOWN_MESSAGE){b.state.set(k+".orphaned",true);b.save();return;}throw ex;}
  if(!msg.getAuthor().getId().equals(b.guild.getSelfMember().getId())){b.state.set(k+".orphaned",true);b.save();return;}
  boolean closed=b.state.getBoolean(k+".closed");var a=msg.editMessageEmbeds(embed(b.state.getString(k+".title","Giveaway"),b.state.getString(k+".description",""),b.state.getString(k+".host",""),b.state.getLong(k+".end"),b.state.getInt(k+".count"),distinct(b.state.getStringList(k+".entries")).size(),closed,b.state.getStringList(k+".winners"))).allowedMentions(List.of());
  if(closed)a.setActionRow(summaryButton());else a.setActionRow(join());
  a.complete();b.state.set(k+".dirty",false);b.save();
 }
 void refresh(){
  register();if(commandReady)removePanel();else if(b.panels.formsReady)panel();long now=System.currentTimeMillis();if(now<nextRefresh)return;nextRefresh=now+5000;
  var section=b.state.getConfigurationSection(ROOT);if(section==null)return;
  for(String id:new ArrayList<>(section.getKeys(false))){
   if(!id.matches("[0-9]{15,22}"))continue;String k=key(id);if(b.state.getBoolean(k+".orphaned"))continue;
   try{if(!b.state.getBoolean(k+".closed")&&ended(b.state.getLong(k+".end"),now))draw(k);if(b.state.getBoolean(k+".dirty"))publish(id,k);}
   catch(Exception ex){b.gate.notice("giveaway114:"+id+":"+DiscordSync647.error(ex),"SMP Giveaway "+id+": "+SmpDiscordLayout.diagnostic(ex));}
  }
 }
}
