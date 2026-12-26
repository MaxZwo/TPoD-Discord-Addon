package de.maxzwo.tpoddiscord;

import java.util.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import github.scarsz.discordsrv.DiscordSRV;

/** Both plugins register /discord; attach to both so load order cannot hide verify. */
final class SmpDiscordCommands {
    static final List<String> SUBS=List.of("verify","unverify");
    final DiscordAddon addon;
    final List<Hook> hooks=new ArrayList<>();
    SmpDiscordCommands(DiscordAddon addon) { this.addon=addon; }
    void install() {
        PluginCommand core=((JavaPlugin)addon.core).getCommand("discord");
        PluginCommand srv=DiscordSRV.getPlugin().getCommand("discord");
        if(core==null) throw new IllegalStateException("SMP-Core-Befehl /discord fehlt.");
        for(PluginCommand command:new LinkedHashSet<>(Arrays.asList(core,srv))) {
            if(command==null) continue;
            Hook h=new Hook(command);
            hooks.add(h);
            command.setExecutor(h);
            command.setTabCompleter(h);
        }
    }
    void close() {
        for(Hook h:hooks) {
            if(h.command.getExecutor()==h) h.command.setExecutor(h.original);
            if(h.command.getTabCompleter()==h) h.command.setTabCompleter(h.originalTab);
        }
        hooks.clear();
    }
    static boolean handles(String[] args) {
        return args.length>0 && SUBS.contains(args[0].toLowerCase(Locale.ROOT));
    }
    static List<String> matching(String prefix) {
        return SUBS.stream().filter(s->s.startsWith(prefix.toLowerCase(Locale.ROOT))).toList();
    }
    final class Hook implements TabExecutor {
        final PluginCommand command;
        final CommandExecutor original;
        final TabCompleter originalTab;
        Hook(PluginCommand command) {
            this.command=command; original=command.getExecutor(); originalTab=command.getTabCompleter();
        }
        public boolean onCommand(CommandSender sender,Command cmd,String label,String[] args) {
            if(args.length==0 && sender instanceof Player player) {
                Discord640.sendInvite(player);return true;
            }
            if(!handles(args)) return original.onCommand(sender,cmd,label,args);
            if(!(sender instanceof Player p)) { sender.sendMessage("Dieser Befehl ist nur im Spiel verfügbar.");return true; }
            if(!addon.enabled || Discord640.config==null) {
                p.sendMessage(Pets608.text("&cDie Discord-Verifizierung wurde noch nicht aktiviert."));
                return true;
            }
            Discord640.execute(p,args);return true;
        }
        public List<String> onTabComplete(CommandSender sender,Command cmd,String alias,String[] args) {
            if(sender instanceof Player && args.length>1 && handles(args)) return List.of();
            TabCompleter fallback=originalTab!=null?originalTab:original instanceof TabCompleter tc?tc:null;
            List<String> old=fallback==null?null:fallback.onTabComplete(sender,cmd,alias,args);
            if(!(sender instanceof Player)||args.length!=1) return old;
            Set<String> result=new LinkedHashSet<>(matching(args[0]));
            if(old!=null) result.addAll(old);
            return new ArrayList<>(result);
        }
    }
}
