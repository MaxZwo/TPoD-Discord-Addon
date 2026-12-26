package de.maxzwo.tpoddiscord;

import java.util.*;
import org.bukkit.configuration.file.YamlConfiguration;
import github.scarsz.discordsrv.dependencies.jda.api.EmbedBuilder;
import github.scarsz.discordsrv.dependencies.jda.api.Permission;
import github.scarsz.discordsrv.dependencies.jda.api.entities.*;
import github.scarsz.discordsrv.dependencies.jda.api.interactions.components.*;
import github.scarsz.discordsrv.dependencies.jda.api.exceptions.ErrorResponseException;
import github.scarsz.discordsrv.dependencies.jda.api.requests.ErrorResponse;

/** SMP ticket lifecycle; all mutations run serially on DiscordBridge640.worker. */
final class SmpTickets113 {
 static final String CLAIM="tpod:ticket:claim113", CLOSE=DiscordPanels641.CLOSE, VOICE="tpod:ticket:voice113", YES="tpod:ticket:yes113", OBJECT="tpod:ticket:object113";
 static final Set<String> ACTIONS=Set.of(CLAIM,CLOSE,VOICE,YES,OBJECT);
 static final long DAY=86_400_000L;
 static final long VIEW=Permission.VIEW_CHANNEL.getRawValue(), WRITE=Permission.MESSAGE_WRITE.getRawValue();
 static final long ACCESS=Permission.getRaw(Permission.VIEW_CHANNEL,Permission.MESSAGE_READ,Permission.MESSAGE_WRITE,Permission.MESSAGE_ATTACH_FILES,Permission.MESSAGE_EMBED_LINKS);
 static final long READ=Permission.getRaw(Permission.VIEW_CHANNEL,Permission.MESSAGE_READ);
 final DiscordBridge640 b;
 final SmpTicketVoice114 voices;
 long next;
 SmpTickets113(DiscordBridge640 b){this.b=b;this.voices=new SmpTicketVoice114(b);}

 static String key(String id){return "tickets."+id;}
 static boolean waiting(YamlConfiguration s,String k){return s.getLong(k+".resolution-at")>0&&!s.getBoolean(k+".closed");}
 static boolean elapsed(long since,long now){return since>0&&now>=since&&now-since>=DAY;}
 static boolean validAction(String action,boolean closed,boolean claimed,boolean pending,boolean team,boolean owner){
  if(closed)return false;
  return switch(action){
   case CLAIM -> team&&!claimed&&!pending;
   case CLOSE,VOICE -> team&&claimed&&!pending;
   case YES,OBJECT -> owner&&claimed&&pending;
   default -> false;
  };
 }
 static List<Button> mainButtons(boolean claimed,boolean closed,boolean pending){
  if(closed||pending)return List.of();
  if(!claimed)return List.of(Button.success(CLAIM,"Beanspruchen").withEmoji(Emoji.fromUnicode("😉")));
  return List.of(Button.danger(CLOSE,"Schließen").withEmoji(Emoji.fromUnicode("🔒")),
                 Button.primary(VOICE,"Voice-Chat").withEmoji(Emoji.fromUnicode("🔊")));
 }
 static List<Button> resolutionButtons(){
  return List.of(Button.success(YES,"Anliegen geklärt!").withEmoji(Emoji.fromUnicode("😊")),
                 Button.danger(OBJECT,"Einspruch").withEmoji(Emoji.fromUnicode("✋")));
 }
 Category archive(){return b.guild.getCategoryById(b.ticketCategoryId);}
 Category activeCategory(){
  TextChannel panel=b.guild.getTextChannelById(b.ticketChannelId);
  Category parent=panel==null?null:panel.getParent();
  String saved=b.community.layout.remembered("category-support");
  if(!saved.isBlank()){Category c=b.guild.getCategoryById(saved);if(c!=null)return c;}
  return parent==null?archive():parent;
 }
 boolean managed(TextChannel c,String k){
  if(c==null||!b.guildId.equals(c.getGuild().getId())||c.getParent()==null)return false;
  long n=b.state.getLong(k+".number");String owner=b.state.getString(k+".owner","");
  if(n<=0||!owner.matches("[0-9]{15,22}"))return false;
  String parent=c.getParent().getId();Category active=activeCategory();
  return (parent.equals(b.ticketCategoryId)||active!=null&&parent.equals(active.getId()))&&
    Set.of(Long.toString(n),"ticket-"+n,"geschlossen-"+n).contains(c.getName());
 }
 static String unranked(String display){
  String name=display.replaceAll("[\\r\\n]"," ").strip();
  // Discord nicknames can already contain the rank; remove only known TPoD rank labels.
  while(name.startsWith("[")){
   int end=name.indexOf(']');if(end<0)break;
   String tag=name.substring(1,end).strip();
   if(DiscordAddon.SMP_RANKS.stream().noneMatch(r->DiscordAddon.label(r).equalsIgnoreCase(tag)))break;
   name=name.substring(end+1).strip();
  }
  return name.isBlank()?"Teammitglied":name;
 }
 String name(Member m){return unranked(m.getEffectiveName());}
 EmbedBuilder embed(int color,String title,String description){
  return new EmbedBuilder().setColor(color).setTitle(title).setDescription(description);
 }
 Message send(TextChannel c,EmbedBuilder e,List<Button> buttons){
  var a=c.sendMessageEmbeds(e.build()).allowedMentions(List.of());if(!buttons.isEmpty())a.setActionRow(buttons);return a.complete();
 }
 Message own(TextChannel c,String id){
  if(id==null||id.isBlank())return null;
  try{
   Message m=c.retrieveMessageById(id).complete();
   return m.getAuthor().getId().equals(b.guild.getSelfMember().getId())?m:null;
  }catch(ErrorResponseException ex){if(ex.getErrorResponse()==ErrorResponse.UNKNOWN_MESSAGE)return null;throw ex;}
 }
 void editButtons(Message m,List<Button> buttons){
  List<ActionRow> desired=buttons.isEmpty()?List.of():List.of(ActionRow.of(buttons));
  // Equality is normalized using component data, including emoji and style.
  if(m.getActionRows().stream().map(r->r.toData().toString()).toList().equals(desired.stream().map(r->r.toData().toString()).toList()))return;
  m.editMessageComponents(desired).complete();
 }
 void controls(TextChannel c,String k){
  boolean closed=b.state.getBoolean(k+".closed"),claimed=b.state.contains(k+".claimed-by"),pending=waiting(b.state,k);
  Message intro=own(c,b.state.getString(k+".close-message",""));
  List<Button> buttons=mainButtons(claimed,closed,pending);
  if(intro==null&&!closed){
   intro=send(c,embed(0xFFCC00,"Ticket #"+b.state.getLong(k+".number"),"Das Support-Team bearbeitet dein Anliegen hier."),buttons);
   b.state.set(k+".close-message",intro.getId());b.save();
  }else if(intro!=null)editButtons(intro,buttons);
  String rid=b.state.getString(k+".resolution-message","");
  Message resolution=own(c,rid);
  if(pending&&resolution==null){
   String staff=unranked(b.state.getString(k+".resolved-by-name","Ein Teammitglied"));
   resolution=send(c,resolutionEmbed(staff).addField("Grund",reason(b.state.getString(k+".resolution-reason","")),false),resolutionButtons());
   b.state.set(k+".resolution-message",resolution.getId());b.state.set(k+".resolution-at",System.currentTimeMillis());b.save();
  }else if(resolution!=null)editButtons(resolution,pending?resolutionButtons():List.of());
 }
 EmbedBuilder resolutionEmbed(String staff){
  return embed(0x39D353,"Ist dein Anliegen gelöst?",
   "**"+staff+"** hat dein Ticket als erledigt markiert.\n\n"+
   "Bestätige die Lösung mit **Anliegen geklärt!**. Ohne Rückmeldung wird dein Ticket nach **24 Stunden** automatisch geschlossen.\n\n"+
   "Brauchst du noch Hilfe? Wähle **Einspruch**, damit das Team dein Ticket weiterbearbeitet.");
 }
 String handle(Member m,TextChannel c,String id,String message){
  if(m==null||c==null)return "Dieses Ticket ist nicht erreichbar.";
  String k=key(c.getId());if(!managed(c,k))return "Dieses Ticket ist nicht mehr gültig.";
  String owner=b.state.getString(k+".owner",""),expected=b.state.getString(k+(id.equals(YES)||id.equals(OBJECT)?".resolution-message":".close-message"),"");
  if(!expected.equals(message))return "Dieser Button ist nicht mehr gültig.";
  boolean team=b.support(m),isOwner=owner.equals(m.getId()),claimed=b.state.contains(k+".claimed-by"),pending=waiting(b.state,k);
  if(!validAction(id,b.state.getBoolean(k+".closed"),claimed,pending,team,isOwner)){
   if(id.equals(CLOSE)&&!team)return "Du kannst als Spieler keine Tickets schließen!";
   if(id.equals(CLAIM)&&!team)return "Nur das Support-Team kann Tickets beanspruchen.";
   if(id.equals(VOICE)&&!team)return "Nur das Support-Team kann den Voice-Chat freigeben.";
   if(id.equals(YES)||id.equals(OBJECT))return "Nur der Ticketersteller kann auf die aktuelle Rückfrage antworten.";
   return "Diese Aktion ist für den aktuellen Ticketstatus nicht verfügbar.";
  }
  return switch(id){
   case CLAIM -> {
    b.state.set(k+".claimed-by",m.getId());b.state.set(k+".claimed-name",name(m));b.save();
    controls(c,k);
    send(c,new EmbedBuilder().setColor(0x39D353).setAuthor(name(m)+" übernimmt nun dein Ticket!",null,m.getUser().getEffectiveAvatarUrl()),List.of());
    yield "Du hast das Ticket übernommen.";
   }
   case CLOSE -> "Bitte nutze das Formular zur Ticket-Schließung.";
   case VOICE -> {
    if(b.manager().getUuid(owner)==null)yield "Der Ticketersteller ist nicht mehr verifiziert.";
    boolean alreadyOpen=b.state.getBoolean(k+".voice114-confirmed");String voice;
    try{voice=voices.open(c,k);}
    catch(Exception ex){b.gate.notice("voice114:"+c.getId()+":"+DiscordSync647.error(ex),"SMP Ticket Voice "+c.getId()+": "+SmpDiscordLayout.diagnostic(ex));yield "Der Voice-Chat konnte nicht freigegeben werden. "+SmpDiscordLayout.diagnostic(ex);}
    if(!alreadyOpen)send(c,new EmbedBuilder().setColor(0x5865F2).setAuthor(name(m)+" hat den Voice-Chat angefordert!",null,m.getUser().getEffectiveAvatarUrl()),List.of());
    yield "Der Voice-Chat wurde freigegeben: <#"+voice+">.";
   }
   case YES -> {finish(c,k,reason(b.state.getString(k+".resolution-reason","")));yield "Dein Ticket wurde geschlossen. Vielen Dank für deine Rückmeldung!";}
   case OBJECT -> {
    b.state.set(k+".resolution-at",null);b.save();controls(c,k);
    b.state.set(k+".resolution-message",null);b.state.set(k+".resolved-by-name",null);b.state.set(k+".resolution-reason",null);b.save();
    send(c,embed(0xED4245,"Einspruch erhalten","Das Anliegen ist noch offen. Das Support-Team bearbeitet dein Ticket weiter."),List.of());
    yield "Dein Ticket bleibt geöffnet.";
   }
   default -> "Unbekannte Ticket-Aktion.";
  };
 }
 static String reason(String value){String v=value==null?"":value.strip();return v.isBlank()?"Anliegen geklärt.":v.substring(0,Math.min(v.length(),500));}
 String requestClose(Member m,TextChannel c){return b.support(m)?"Bitte benutze den Schließen-Button, um eine Begründung anzugeben.":"Du kannst als Spieler keine Tickets schließen!";}
 String requestClose(Member m,TextChannel c,String msg,String why){
  if(c==null)return "Dieses Ticket ist nicht erreichbar.";
  String k=key(c.getId());if(!managed(c,k))return "Dieses Ticket ist nicht mehr gültig.";
  if(!b.support(m))return "Du kannst als Spieler keine Tickets schließen!";
  if(!msg.equals(b.state.getString(k+".close-message","")))return "Dieser Button ist nicht mehr gültig.";
  if(b.state.getBoolean(k+".closed"))return "Dieses Ticket ist bereits geschlossen.";
  if(!b.state.contains(k+".claimed-by"))return "Bitte beanspruche das Ticket zuerst.";
  if(waiting(b.state,k))return "Das Ticket wartet bereits auf die Rückmeldung des Spielers.";
  b.state.set(k+".resolution-at",System.currentTimeMillis());b.state.set(k+".resolved-by-name",name(m));b.state.set(k+".resolution-reason",reason(why));b.state.set(k+".resolution-message",null);b.save();
  controls(c,k);return "Der Spieler wurde um eine Bestätigung gebeten.";
 }
 void archivePermissions(TextChannel c,String k){
  Category archive=archive();if(archive==null)throw new IllegalStateException("Ticket-Archiv fehlt.");
  long no=b.state.getLong(k+".number");String owner=b.state.getString(k+".owner","");
  var a=c.getManager().putMemberPermissionOverride(Long.parseLong(owner),0,VIEW|WRITE)
    .putRolePermissionOverride(b.guild.getIdLong(),0,VIEW|WRITE);
  for(String team:b.ticketTeamIds())a.putRolePermissionOverride(Long.parseLong(team),READ,WRITE);
  a.putMemberPermissionOverride(b.guild.getSelfMember().getIdLong(),ACCESS|Permission.MANAGE_CHANNEL.getRawValue(),0)
   .setName("geschlossen-"+no).setParent(archive).reason("TPoD: geschlossenes Ticket ins Archiv").complete();
 }
 void finish(TextChannel c,String k,String reason){
  if(b.state.getBoolean(k+".closed"))return;
  // Hide player and archive first; only then persist successful closure and its independent retention timer.
  archivePermissions(c,k);
  b.state.set(k+".closed",true);b.state.set(k+".closed-at",System.currentTimeMillis());b.state.set(k+".close-reason",reason);b.state.set(k+".voice-open",false);b.state.set(k+".resolution-at",null);b.save();
  try{controls(c,k);}catch(Exception ex){b.warn("Ticket-Buttons: "+DiscordSync647.error(ex));}
  try{voices.close(c.getId());}catch(Exception ex){b.warn("Ticket-Voice schließen: "+DiscordSync647.error(ex));}
  notifyOwner(k);
 }
 void notifyOwner(String k){
  if(b.state.getBoolean(k+".closure-dm-attempted")||!b.state.contains(k+".close-reason"))return;
  b.state.set(k+".closure-dm-attempted",true);b.save();
  String owner=b.state.getString(k+".owner","");
  try{
   User u=b.attached.retrieveUserById(owner).complete();
   u.openPrivateChannel().complete().sendMessageEmbeds(new EmbedBuilder().setColor(0xFFCC00)
    .setAuthor("TPoD SMP • Ticket-System",null,b.guild.getSelfMember().getUser().getEffectiveAvatarUrl())
    .setTitle("📩 Dein Ticket ist geschlossen")
    .setDescription("Danke, dass du unseren Support genutzt hast! Wir hoffen, dass wir dir weiterhelfen konnten. 🤝\n\n**Grund der Schließung:**\n"+b.state.getString(k+".close-reason")+"\n\nTicket-ID: "+b.state.getLong(k+".number")).build()).allowedMentions(List.of()).complete();
  }catch(Exception ex){b.warn("Ticket "+b.state.getLong(k+".number")+": Direktnachricht konnte nicht zugestellt werden.");}
 }
 void refresh(){
  long now=System.currentTimeMillis();if(!b.ticketsEnabled||now<next)return;next=now+60_000;
  try{voices.reorder();}catch(Exception ex){b.gate.notice("voice-order115:"+DiscordSync647.error(ex),"SMP Ticket-Voice Reihenfolge: "+SmpDiscordLayout.diagnostic(ex));}
  var section=b.state.getConfigurationSection("tickets");if(section==null)return;
  for(String id:new ArrayList<>(section.getKeys(false))){
   if(!id.matches("[0-9]{15,22}"))continue;
   String k=key(id);TextChannel c=b.guild.getTextChannelById(id);
   try{
    if(b.state.getBoolean(k+".closed"))voices.close(id);
    if(!managed(c,k))continue;
    if(b.state.getBoolean(k+".closed")){
     if(!c.getParent().getId().equals(b.ticketCategoryId)||!c.getName().equals("geschlossen-"+b.state.getLong(k+".number")))archivePermissions(c,k);
     controls(c,k);notifyOwner(k);continue;
    }
    if(waiting(b.state,k)&&!b.state.getString(k+".resolution-message","").isBlank()&&elapsed(b.state.getLong(k+".resolution-at"),now)){
     if(own(c,b.state.getString(k+".resolution-message",""))!=null){finish(c,k,reason(b.state.getString(k+".resolution-reason","")));continue;}
    }
    Category active=activeCategory();String target="ticket-"+b.state.getLong(k+".number");
    if(active!=null&&(!c.getParent().equals(active)||!c.getName().equals(target))){
     // Explicit private overwrites stay intact when moving, never sync to the public support category.
     c.getManager().putRolePermissionOverride(b.guild.getIdLong(),0,VIEW).setParent(active).setName(target).reason("TPoD offenes Support-Ticket").complete();
    }
    controls(c,k);
    if(b.state.getBoolean(k+".voice-open")&&!b.state.getBoolean(k+".voice114-confirmed"))try{voices.open(c,k);}
    catch(Exception ex){b.gate.notice("voice-migration114:"+id+":"+DiscordSync647.error(ex),"SMP Ticket Voice "+id+": "+SmpDiscordLayout.diagnostic(ex));}
   }catch(Exception ex){b.gate.notice("ticket113:"+id+":"+DiscordSync647.error(ex),"SMP Ticket "+id+": "+DiscordSync647.error(ex));}
  }
 }
}
