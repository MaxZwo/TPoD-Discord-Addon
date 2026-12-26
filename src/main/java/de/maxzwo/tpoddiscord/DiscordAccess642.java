package de.maxzwo.tpoddiscord;
import java.util.*;
final class DiscordAccess642 {
 static final Set<String> TEAM=Set.of("supporter","moderator","developer","admin","inhaber");
 record Bits(long allow,long deny){}
 static Bits override(long allow,long deny,long requiredAllow,long requiredDeny){if((requiredAllow&requiredDeny)!=0)throw new IllegalArgumentException("Widersprüchliche Kanalrechte");return new Bits((allow|requiredAllow)&~requiredDeny,(deny|requiredDeny)&~requiredAllow);}
 static Set<String> teamRoles(Map<String,String> roles){Set<String> out=new HashSet<>();for(String rank:TEAM){String id=roles.get(rank);if(id!=null&&!id.isBlank())out.add(id);}return Set.copyOf(out);}
 static Set<String> extraSupport(String rank,Map<String,String> roles,Collection<String> extras){if(!TEAM.contains(rank))return Set.of();Set<String> result=new HashSet<>(extras);result.removeAll(roles.values());return Set.copyOf(result);}
}
