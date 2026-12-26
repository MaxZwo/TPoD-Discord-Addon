package de.maxzwo.tpoddiscord;
import java.util.*;
/** Only the configured verification/rank roles belong to this integration. */
final class DiscordRoles640 {
 record Delta(Set<String> add,Set<String> remove){}
 static Delta plan(Set<String> current,Set<String> managed,Set<String> desired){Set<String> add=new HashSet<>(desired);add.retainAll(managed);add.removeAll(current);Set<String> remove=new HashSet<>(current);remove.retainAll(managed);remove.removeAll(desired);return new Delta(Set.copyOf(add),Set.copyOf(remove));}
}
