package de.maxzwo.tpoddiscord;
import java.nio.file.*;import java.util.*;import java.lang.reflect.*;
import org.bukkit.configuration.file.YamlConfiguration;import org.bukkit.plugin.Plugin;import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
final class LuxuryAccounts582 {
 static void atomic(YamlConfiguration data,Path dest)throws Exception{
  Files.createDirectories(dest.toAbsolutePath().getParent());Path t=Files.createTempFile(dest.toAbsolutePath().getParent(),".tpod-discord-", ".tmp");
  try{data.save(t.toFile());try{Files.move(t,dest,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException e){Files.move(t,dest,StandardCopyOption.REPLACE_EXISTING);}}finally{Files.deleteIfExists(t);}
 }
}
final class Pets608 {
 static net.kyori.adventure.text.Component text(String text){return LegacyComponentSerializer.legacyAmpersand().deserialize(text);}
 static void no(org.bukkit.entity.Player p){}
}
final class RankColor446 {
 static String color(String rank){return "§x"+String.format("%06x",DiscordAddon.color(rank,true)).replaceAll("(.)","§$1");}
}
