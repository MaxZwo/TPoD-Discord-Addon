package de.maxzwo.tpoddiscord;
import java.util.*;
import com.google.gson.*;
import github.scarsz.discordsrv.dependencies.jda.api.Permission;
import github.scarsz.discordsrv.dependencies.jda.api.entities.Role;
import github.scarsz.discordsrv.dependencies.jda.internal.requests.Route;
/** Gates ordinary public channels without making private channels public. */
final class DiscordGate650 {
 static final long VIEW=1L<<10;
 static boolean publicView(JsonArray entries,String everyone,long base){long allow=0,deny=0;if(entries!=null)for(JsonElement e:entries){JsonObject o=e.getAsJsonObject();if(o.get("type").getAsInt()==0&&everyone.equals(o.get("id").getAsString())){allow=bits(o,"allow");deny=bits(o,"deny");}}return (((base&~deny)|allow)&VIEW)!=0;}
 static long bits(JsonObject o,String key){return o.has(key)?Long.parseUnsignedLong(o.get(key).getAsString()):0;}
 static JsonArray plan(JsonArray old,String everyone,String verified,String bot,long base,boolean previouslyPublic,Set<String> botRoles){JsonArray out=old==null?new JsonArray():old.deepCopy();boolean publicChannel=previouslyPublic||publicView(old,everyone,base);
  if(publicChannel)for(JsonElement e:out){JsonObject o=e.getAsJsonObject();String id=o.get("id").getAsString();if(!id.equals(everyone)&&!id.equals(verified)&&!id.equals(bot)&&!(o.get("type").getAsInt()==0&&botRoles.contains(id)))o.addProperty("allow",Long.toUnsignedString(bits(o,"allow")&~VIEW));}
  DiscordCommunity644.merge(out,everyone,0,0,VIEW);
  if(publicChannel)DiscordCommunity644.merge(out,verified,0,VIEW,0);
  DiscordCommunity644.merge(out,bot,1,VIEW,0);return out;
 }
 final DiscordBridge640 bridge;long next;final Set<String> warnings=java.util.concurrent.ConcurrentHashMap.newKeySet();
 DiscordGate650(DiscordBridge640 bridge){this.bridge=bridge;}
 void refresh(){if(!Discord640.config.getBoolean("permissions.manage-public-channels",true)||System.currentTimeMillis()<next)return;next=System.currentTimeMillis()+60_000;
  JsonArray channels=new github.scarsz.discordsrv.dependencies.jda.internal.requests.RestActionImpl<JsonArray>(bridge.attached,Route.get("guilds/{guild_id}/channels").compile(bridge.guildId),(github.scarsz.discordsrv.dependencies.jda.api.utils.data.DataObject)null,(response,request)->JsonParser.parseString(response.getArray().toString()).getAsJsonArray()).complete();apply(channels);
 }
 void apply(JsonArray channels){Set<String> bots=new HashSet<>();for(Role r:bridge.guild.getRoles())if(r.hasPermission(Permission.ADMINISTRATOR))bots.add(r.getId());for(Role r:bridge.guild.getSelfMember().getRoles())bots.add(r.getId());
  long base=bridge.guild.getPublicRole().getPermissionsRaw();
  for(JsonElement element:channels){JsonObject c=element.getAsJsonObject();String id=c.get("id").getAsString();if(id.equals(bridge.channelId)||bridge.guildId.equals(DiscordAddon.SMP_GUILD)&&id.equals(bridge.state.getString(SmpDiscordLayout.ROOT+".ids.team-chat","")))continue;String key="verification-gate650."+id;try{JsonArray old=c.getAsJsonArray("permission_overwrites");boolean wasPublic=bridge.state.getBoolean(key+".public",false)||publicView(old,bridge.guildId,base);JsonArray updated=plan(old,bridge.guildId,bridge.verifiedId,bridge.guild.getSelfMember().getId(),base,wasPublic,bots);
    if(!bridge.state.contains(key+".original")){bridge.state.set(key+".original",c.toString());bridge.state.set(key+".public",wasPublic);bridge.save();}
    if(!updated.equals(old)){JsonObject payload=new JsonObject();payload.add("permission_overwrites",updated);bridge.community.rest(Route.patch("channels/{channel_id}"),payload,id);}
    if(old!=null)for(JsonElement e:old){JsonObject o=e.getAsJsonObject();String holder=o.get("id").getAsString();if((bits(o,"allow")&VIEW)==0||holder.equals(bridge.guildId)||holder.equals(bridge.verifiedId)||holder.equals(bridge.guild.getSelfMember().getId()))continue;
     if(!wasPublic&&(o.get("type").getAsInt()==1||!bots.contains(holder)&&!bridge.roles.containsValue(holder)&&!bridge.supportIds.contains(holder)))notice(id+":"+holder,"TPoD Verifizierung: Zusätzliche private Sichtfreigabe in Kanal "+id+" für "+holder+" bleibt erhalten. Prüfen, ob diese Person/Rolle auch unverifizierte Mitglieder enthält.");}
   }catch(Exception ex){notice(id+DiscordSync647.error(ex),"TPoD Verifizierung: Sichtbarkeit von Kanal "+id+" konnte nicht abgesichert werden ("+DiscordSync647.error(ex)+"). Dem Bot Kanäle und Berechtigungen verwalten erlauben.");}}
 }
 void notice(String key,String text){if(warnings.add(key)&&Discord640.plugin!=null)Discord640.plugin.getLogger().warning(text);}
}
