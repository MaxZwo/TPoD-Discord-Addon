package de.maxzwo.tpoddiscord;
import java.util.*;
import github.scarsz.discordsrv.dependencies.jda.api.entities.*;import github.scarsz.discordsrv.dependencies.jda.api.Permission;
import github.scarsz.discordsrv.dependencies.jda.api.exceptions.ErrorResponseException;
final class DiscordSync647 {
 static String error(Throwable ex){for(Throwable t=ex;t!=null;t=t.getCause())if(t instanceof ErrorResponseException e)return "Discord "+e.getErrorCode()+" / "+e.getErrorResponse().name();return ex.getClass().getSimpleName();}
 static void hoist(DiscordBridge640 b){
  if(!b.state.getBoolean("smp-layout104.roles-checked")){
   try{
    Role verified=b.guild.getRoleById(b.verifiedId);
    if(verified!=null&&verified.hasPermission(Permission.ADMINISTRATOR)&&b.guild.getSelfMember().canInteract(verified)){
     b.state.set("smp-layout104.role-original."+verified.getId(),Long.toUnsignedString(verified.getPermissionsRaw()));b.save();
     verified.getManager().setPermissions(verified.getPermissionsRaw()&~Permission.ADMINISTRATOR.getRawValue()).reason("TPoD: Verifiziert darf Kanalrechte nicht umgehen").complete();
    }
    for(var e:b.roles.entrySet())if(!Set.of("admin","inhaber").contains(e.getKey())){
     Role r=b.guild.getRoleById(e.getValue());if(r!=null&&r.hasPermission(Permission.ADMINISTRATOR)&&b.guild.getSelfMember().canInteract(r)){
      b.state.set("smp-layout104.role-original."+r.getId(),Long.toUnsignedString(r.getPermissionsRaw()));b.save();
      r.getManager().setPermissions(r.getPermissionsRaw()&~Permission.ADMINISTRATOR.getRawValue()).reason("TPoD: Nicht-Admin-Rang darf Kanalrechte nicht umgehen").complete();
     }
    }
    var order=b.guild.modifyRolePositions(true);var before=new ArrayList<>(order.getCurrentOrder());List<Integer> positions=new ArrayList<>();for(int i=0;i<before.size();i++)if(b.roles.containsValue(before.get(i).getId()))positions.add(i);
    if(positions.size()==DiscordAddon.SMP_RANKS.size()){var after=new ArrayList<>(before);for(int i=0;i<positions.size();i++)after.set(positions.get(i),b.guild.getRoleById(b.roles.get(DiscordAddon.SMP_RANKS.get(i))));if(!before.equals(after)){Map<String,Integer> index=new HashMap<>();for(int i=0;i<after.size();i++)index.put(after.get(i).getId(),i);order.sortOrder(Comparator.comparingInt(r->index.getOrDefault(r.getId(),Integer.MAX_VALUE))).complete();}}
    b.state.set("smp-layout104.roles-checked",true);b.save();
   }catch(Exception ex){b.warn("SMP Rang-Hierarchie: "+error(ex));}
  }

  for(var entry:b.roles.entrySet()){Role r=b.guild.getRoleById(entry.getValue());if(r==null||!b.guild.getSelfMember().canInteract(r))continue;
   int color=DiscordAddon.color(entry.getKey(),true);if(!r.isHoisted()||r.getColorRaw()!=color)try{r.getManager().setHoisted(true).setColor(color).reason("TPoD SMP Rangdarstellung").complete();}catch(Exception ex){b.warn("SMP Rangdarstellung: "+error(ex));}}
 }
}
