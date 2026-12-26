package de.maxzwo.tpoddiscord;

import com.google.gson.*;
import java.util.*;
import github.scarsz.discordsrv.dependencies.jda.internal.requests.*;
import github.scarsz.discordsrv.dependencies.okhttp3.MediaType;
import github.scarsz.discordsrv.dependencies.okhttp3.RequestBody;

/** Native SMP forums, preserving legacy text-channel IDs and messages in read-only archives. */
final class SmpDiscordForums {
    static final int FORUM=15, REQUIRE_TAG=1<<4;
    static final Map<String,String> LEGACY_IDS=Map.of("feedback","1585665986827133048","item-ideas","1585665988182147162");
    static final long THREAD_WRITE=1L<<38, PUBLIC_THREAD=1L<<35, PRIVATE_THREAD=1L<<36,
        MANAGE_THREADS=1L<<34, MANAGE_CHANNEL=1L<<4, MANAGE_MESSAGES=1L<<13;
    static final long POST=SmpDiscordLayout.WRITE|THREAD_WRITE|PUBLIC_THREAD|PRIVATE_THREAD;
    record Tag(String name,String emoji){}
    record Spec(String key,String name,String topic,List<Tag> tags){}
    static final List<Spec> SPECS=List.of(
        new Spec("feedback","📝feedback",
            "Du hast Feedback zu TPoD-SMP? Lass es uns gerne hören! 👍\n\nBitte achte darauf, dass du konstruktives Feedback gibst. Stumpfe Negativität oder Hassrede werden hier nicht geduldet.\n\n**Wichtig:** Für Projekt- und Verbesserungsideen nutze 💡projektideen.",
            List.of(new Tag("Bau-Welt","🏠"),new Tag("Survival","🌍"),new Tag("Event","⭐"),new Tag("Allgemein","💬"),new Tag("Sonstiges",""))),
        new Spec("item-ideas","💡projektideen",
            "Hier könnt ihr eure Projektideen und Vorschläge für TPoD-SMP einbringen, zum Beispiel neue Features, Bauprojekte, Events oder Spezialitems.\n\n❗ **Wichtiger Hinweis:** Hier sammeln wir ausschließlich Vorschläge. Auch wenn eine Idee gut ankommt, prüfen wir zunächst, ob sie sinnvoll ist und zum Server passt.\n\n⏰ **Wann wird meine Idee umgesetzt?**\nEs gibt keinen festen Zeitplan für die Umsetzung. Wir bitten daher um Verständnis und etwas Geduld.",
            List.of(new Tag("Bauhelfer","🧱"),new Tag("Vanilla Crafting","🪛"),new Tag("Spezial Drops","✨"),new Tag("Event","⭐"),new Tag("Sonstiges","")))
    );
    static Spec spec(String key){return SPECS.stream().filter(s->s.key().equals(key)).findFirst().orElse(null);}
    static String archiveName(Spec spec){return spec.name()+"-archiv";}
    static boolean nameMatches(String name,Spec spec){return SmpDiscordLayout.sameName(name,spec.name())||spec.key().equals("item-ideas")&&SmpDiscordLayout.sameName(name,"💡item-ideen");}
    static boolean archiveMatches(String name,Spec spec){return SmpDiscordLayout.sameName(name,archiveName(spec))||spec.key().equals("item-ideas")&&SmpDiscordLayout.sameName(name,"💡item-ideen-archiv");}
    static String field(JsonObject o,String key){JsonElement e=o.get(key);return e==null||e.isJsonNull()?"":e.getAsString();}
    static int number(JsonObject o,String key){String s=field(o,key);return s.isBlank()?0:Integer.parseInt(s);}
    static boolean required(JsonObject c){return (number(c,"flags")&REQUIRE_TAG)!=0;}
    static JsonArray forumRights(String guild,String verified,String bot){
        long view=SmpDiscordLayout.VIEW, messages=SmpDiscordLayout.CHAT|THREAD_WRITE;
        JsonArray out=new JsonArray();
        out.add(DiscordCommunity644.allow(guild,0,0,view|POST));
        out.add(DiscordCommunity644.allow(verified,0,messages,0));
        out.add(DiscordCommunity644.allow(bot,1,messages|MANAGE_CHANNEL|MANAGE_MESSAGES|MANAGE_THREADS,0));
        return out;
    }
    static JsonArray archiveRights(JsonArray old,String guild,String verified,String bot){
        JsonArray next=old==null?new JsonArray():old.deepCopy();
        // Keep old moderation and visibility restrictions; close writing and creating/replying to threads.
        for(JsonElement e:next){
            JsonObject o=e.getAsJsonObject();
            if(!field(o,"id").equals(bot)){
                o.addProperty("allow",Long.toUnsignedString(DiscordGate650.bits(o,"allow")&~POST));
                o.addProperty("deny",Long.toUnsignedString(DiscordGate650.bits(o,"deny")|POST));
            }
        }
        DiscordCommunity644.merge(next,guild,0,0,SmpDiscordLayout.VIEW|POST);
        DiscordCommunity644.merge(next,verified,0,SmpDiscordLayout.VIEW|SmpDiscordLayout.HISTORY,POST);
        DiscordCommunity644.merge(next,bot,1,SmpDiscordLayout.VIEW|SmpDiscordLayout.HISTORY|MANAGE_CHANNEL,0);
        return next;
    }
    static JsonArray tags(JsonArray existing,Spec s){
        JsonArray out=existing==null?new JsonArray():existing.deepCopy();
        for(Tag t:s.tags()){
            JsonObject match=null;
            for(JsonElement e:out)if(field(e.getAsJsonObject(),"name").equalsIgnoreCase(t.name())){match=e.getAsJsonObject();break;}
            if(match==null){
                if(out.size()>=20)throw new IllegalStateException("Zu viele Forum-Tags: "+s.name());
                match=new JsonObject();match.addProperty("name",t.name());
                if(!t.emoji().isBlank())match.addProperty("emoji_name",t.emoji());
                out.add(match);
            }
            match.addProperty("moderated",false);
        }
        return out;
    }
    static boolean tagsReady(JsonObject channel,Spec s){
        JsonArray actual=channel.getAsJsonArray("available_tags");
        if(actual==null)return false;
        return s.tags().stream().allMatch(t->{
            for(JsonElement e:actual){
                JsonObject a=e.getAsJsonObject();
                if(field(a,"name").equalsIgnoreCase(t.name())&&!field(a,"id").isBlank()
                    &&a.has("moderated")&&!a.get("moderated").getAsBoolean())return true;
            }
            return false;
        });
    }
    static JsonObject ensurePatch(JsonObject forum,Spec spec,JsonArray rights){
        JsonObject patch=new JsonObject();
        if(!spec.name().equals(field(forum,"name")))patch.addProperty("name",spec.name());
        if(!spec.topic().equals(field(forum,"topic")))patch.addProperty("topic",spec.topic());
        if(!required(forum))patch.addProperty("flags",number(forum,"flags")|REQUIRE_TAG);
        if(number(forum,"default_forum_layout")!=1)patch.addProperty("default_forum_layout",1);
        JsonObject emoji=forum.has("default_reaction_emoji")&&forum.get("default_reaction_emoji").isJsonObject()?forum.getAsJsonObject("default_reaction_emoji"):null;
        if(emoji==null||!field(emoji,"emoji_name").equals("👍")||!field(emoji,"emoji_id").isBlank()){
            JsonObject v=new JsonObject();v.add("emoji_id",JsonNull.INSTANCE);v.addProperty("emoji_name","👍");patch.add("default_reaction_emoji",v);
        }
        if(!SmpDiscordLayout.comparable(forum.getAsJsonArray("permission_overwrites")).equals(SmpDiscordLayout.comparable(rights)))patch.add("permission_overwrites",rights);
        return patch;
    }
    // Typed lookup is intentional: Discord can have a text channel and a forum of the same name.
    static JsonObject select(JsonArray all,Spec spec,String parent,int type){
        JsonObject result=null;
        for(JsonElement e:all){
            JsonObject c=e.getAsJsonObject();
            if(SmpDiscordLayout.parent(c).equals(parent)&&SmpDiscordLayout.type(c)==type&&nameMatches(SmpDiscordLayout.name(c),spec)){
                if(result!=null)throw new IllegalStateException("Mehrdeutiger SMP-Kanal: "+spec.name());
                result=c;
            }
        }
        return result;
    }
    interface Writes{
        JsonObject create(JsonObject body);
        JsonObject patch(String id,JsonObject body);
        void backup(JsonObject channel);
        void remember(String key,String id);
    }
    static void update(JsonObject original,JsonObject response){
        if(response==null)throw new IllegalStateException("Discord hat die Kanaländerung nicht bestätigt");
        for(var e:response.entrySet())original.add(e.getKey(),e.getValue().deepCopy());
    }
    static JsonObject migrate(JsonArray all,Spec spec,String parent,String guild,String verified,String bot,Writes writes){
        JsonObject old=select(all,spec,parent,0),forum=select(all,spec,parent,FORUM);
        // User-supplied snowflakes are exact SMP channel identities; guild channel list is the authority.
        JsonObject pinned=SmpDiscordLayout.byId(all,LEGACY_IDS.get(spec.key()));
        if(pinned!=null){
            int kind=SmpDiscordLayout.type(pinned);
            boolean archived=archiveMatches(SmpDiscordLayout.name(pinned),spec);
            boolean named=nameMatches(SmpDiscordLayout.name(pinned),spec);
            if(!SmpDiscordLayout.parent(pinned).equals(parent)||!Set.of(0,FORUM).contains(kind)||(!named&&!archived))
                throw new IllegalStateException("Zugeordnete Kanal-ID "+LEGACY_IDS.get(spec.key())+" passt nicht zur erwarteten Kategorie/Art: "+spec.name());
            if(kind==0&&!archived){
                if(old!=null&&!SmpDiscordLayout.id(old).equals(SmpDiscordLayout.id(pinned)))throw new IllegalStateException("Mehrere Textkanäle für "+spec.name());
                old=pinned;
            }else if(kind==FORUM){
                if(archived||forum!=null&&!SmpDiscordLayout.id(forum).equals(SmpDiscordLayout.id(pinned)))throw new IllegalStateException("Mehrdeutige Forum-ID: "+spec.name());
                forum=pinned;
            }else{
                writes.remember(spec.key()+"-archive",SmpDiscordLayout.id(pinned));
            }
        }
        // Reject unrelated same-name voice/announcement channels rather than modifying them.
        for(JsonElement e:all){JsonObject c=e.getAsJsonObject();if(SmpDiscordLayout.parent(c).equals(parent)&&nameMatches(SmpDiscordLayout.name(c),spec)&&!Set.of(0,FORUM).contains(SmpDiscordLayout.type(c)))throw new IllegalStateException("Unerwarteter Kanaltyp: "+spec.name());}
        JsonArray rights=forumRights(guild,verified,bot);
        if(forum==null){
            JsonObject body=new JsonObject();body.addProperty("name",spec.name());body.addProperty("type",FORUM);body.addProperty("parent_id",parent);
            body.addProperty("topic",spec.topic());body.add("available_tags",tags(null,spec));body.add("permission_overwrites",rights);
            if(old!=null)body.addProperty("position",number(old,"position"));
            forum=writes.create(body);
            if(forum==null||SmpDiscordLayout.type(forum)!=FORUM||!parent.equals(SmpDiscordLayout.parent(forum)))throw new IllegalStateException("Forum-Erstellung nicht bestätigt: "+spec.name());
            all.add(forum);
        }
        // Persist the forum ID immediately, so retries never create a second forum.
        writes.remember(spec.key(),SmpDiscordLayout.id(forum));
        if(!tagsReady(forum,spec)){
            writes.backup(forum);JsonObject patch=new JsonObject();patch.add("available_tags",tags(forum.getAsJsonArray("available_tags"),spec));
            update(forum,writes.patch(SmpDiscordLayout.id(forum),patch));
        }
        if(!tagsReady(forum,spec))throw new IllegalStateException("Discord hat die auswählbaren Kategorien nicht bestätigt: "+spec.name());
        JsonObject patch=ensurePatch(forum,spec,rights);
        if(!patch.isEmpty()){writes.backup(forum);update(forum,writes.patch(SmpDiscordLayout.id(forum),patch));}
        if(!tagsReady(forum,spec)||!ensurePatch(forum,spec,rights).isEmpty())throw new IllegalStateException("Forum-Einstellungen noch nicht bestätigt: "+spec.name());
        // Only archive once the replacement is fully configured. Never delete or recreate old messages.
        if(old!=null){
            writes.backup(old);writes.remember(spec.key()+"-archive",SmpDiscordLayout.id(old));
            JsonObject archive=new JsonObject();archive.addProperty("name",archiveName(spec));
            archive.add("permission_overwrites",archiveRights(old.getAsJsonArray("permission_overwrites"),guild,verified,bot));
            update(old,writes.patch(SmpDiscordLayout.id(old),archive));
            if(!SmpDiscordLayout.sameName(SmpDiscordLayout.name(old),archiveName(spec)))throw new IllegalStateException("Archivierung nicht bestätigt");
        }
        return forum;
    }
    final SmpDiscordLayout layout;
    final DiscordBridge640 bridge;
    long next;
    Boolean communityLive;
    final Map<String,String> lastReports=new HashMap<>();
    volatile String lastStatus="Noch nicht geprüft";
    SmpDiscordForums(SmpDiscordLayout layout){this.layout=layout;this.bridge=layout.bridge;}
    boolean community(){return communityLive!=null?communityLive:bridge.guild!=null&&bridge.guild.getFeatures().contains("COMMUNITY");}
    boolean correctServer(){return !bridge.closed&&Discord640.plugin!=null&&Discord640.plugin.smp&&Discord640.plugin.enabled&&DiscordAddon.SMP_GUILD.equals(bridge.guildId);}
    github.scarsz.discordsrv.dependencies.jda.api.JDA liveJda(){
        if(!correctServer()||!github.scarsz.discordsrv.DiscordSRV.isReady)throw new IllegalStateException("SMP-Addon oder DiscordSRV nicht verbunden");
        var jda=github.scarsz.discordsrv.DiscordSRV.getPlugin().getJda();
        if(jda==null||jda.getGuildById(DiscordAddon.SMP_GUILD)==null)throw new IllegalStateException("Bot ist nicht auf dem erwarteten SMP-Discord");
        return jda;
    }
    JsonObject ensure(JsonArray all,Spec spec,String parent){
        return ensure(all,spec,parent,DiscordApi112.connect(liveJda()));
    }
    JsonObject ensure(JsonArray all,Spec spec,String parent,DiscordApi112 api){
        var guild=liveJda().getGuildById(DiscordAddon.SMP_GUILD);
        var verified=guild.getRoleById(bridge.verifiedId);
        if(verified==null||verified.isPublicRole()||verified.isManaged())throw new IllegalStateException("Verifiziert-Rolle fehlt oder ist ungültig");
        return migrate(all,spec,parent,bridge.guildId,bridge.verifiedId,guild.getSelfMember().getId(),new Writes(){
            public JsonObject create(JsonObject body){return api.create(body);}
            public JsonObject patch(String id,JsonObject body){return api.patchChannel(id,body);}
            public void backup(JsonObject c){layout.backup(c);}
            public void remember(String key,String id){layout.remember(key,id);}
        });
    }
    // User explicitly requested removal of these two old text archives. Never delete a forum,
    // a same-name unrelated channel or an unconverted text channel.
    static boolean deletableArchive(JsonObject c,Spec spec,String parent,String remembered){
        if(c==null||SmpDiscordLayout.type(c)!=0||!parent.equals(SmpDiscordLayout.parent(c))
            ||!archiveMatches(SmpDiscordLayout.name(c),spec))return false;
        String id=SmpDiscordLayout.id(c);
        return id.equals(LEGACY_IDS.get(spec.key()))||(!remembered.isBlank()&&id.equals(remembered));
    }
    void removeArchive(JsonArray all,Spec spec,String parent,JsonObject forum,DiscordApi112 api){
        if(SmpDiscordLayout.type(forum)!=FORUM||!tagsReady(forum,spec)||!required(forum))return;
        String stored=layout.remembered(spec.key()+"-archive");
        for(JsonElement entry:new ArrayList<>(all.asList())){
            JsonObject c=entry.getAsJsonObject();
            if(deletableArchive(c,spec,parent,stored)){
                String id=SmpDiscordLayout.id(c);api.deleteChannel(id);all.remove(entry);
                report(spec.key()+"-archive","SMP: Altes Textarchiv "+archiveName(spec)+" gelöscht.",false,false);
            }
        }
        bridge.state.set(SmpDiscordLayout.ROOT+".ids."+spec.key()+"-archive",null);bridge.save();
    }
    void report(String key,String message,boolean error,boolean force){
        String old=lastReports.put(key,message);
        if(force||!message.equals(old)){
            if(error)Discord640.plugin.getLogger().warning(message);
            else Discord640.plugin.getLogger().info(message);
        }
    }
    static String chatsCategory(JsonArray all,String remembered){
        Set<String> parents=new HashSet<>();
        for(String id:LEGACY_IDS.values()){
            JsonObject pinned=SmpDiscordLayout.byId(all,id);
            if(pinned!=null&&!SmpDiscordLayout.parent(pinned).isBlank())parents.add(SmpDiscordLayout.parent(pinned));
        }
        if(parents.size()==1){
            JsonObject anchored=SmpDiscordLayout.byId(all,parents.iterator().next());
            if(anchored!=null&&SmpDiscordLayout.type(anchored)==4&&SmpDiscordLayout.sameName(SmpDiscordLayout.name(anchored),"Chats"))return SmpDiscordLayout.id(anchored);
        }
        JsonObject c=SmpDiscordLayout.byId(all,remembered);
        if(c!=null&&SmpDiscordLayout.type(c)==4&&SmpDiscordLayout.sameName(SmpDiscordLayout.name(c),"Chats"))return SmpDiscordLayout.id(c);
        c=SmpDiscordLayout.unique(all,"Chats",4,"",true);
        return c==null?"":SmpDiscordLayout.id(c);
    }
    void refresh(){refresh(false);}
    void refresh(boolean force){
        if(!correctServer()||(!force&&System.currentTimeMillis()<next))return;
        DiscordApi112 api;
        try{api=DiscordApi112.connect(liveJda());}catch(Exception e){
            lastStatus=SmpDiscordLayout.diagnostic(e);
            report("connection","SMP Discord: "+lastStatus,true,force);
            return;
        }
        next=System.currentTimeMillis()+120_000L;
        String joins;
        try{
            JsonObject guild=api.guild();
            communityLive=guild.has("features")&&guild.get("features").isJsonArray()?DiscordApi110.community(guild):null;
            JsonObject patch=DiscordApi110.suppressionPatch(guild);
            if(!patch.isEmpty()){api.patchGuild(patch);guild=api.guild();}
            if(!DiscordApi110.suppressionPatch(guild).isEmpty())throw new IllegalStateException("Discord bestätigte die Beitrittsmeldungs-Einstellung nicht");
            joins="Beitrittsmeldungen und Winken deaktiviert";
            report("joins","SMP Discord: "+joins+" (API v10 bestätigt).",false,force);
        }catch(Exception e){
            joins="Beitrittsmeldungen: "+SmpDiscordLayout.diagnostic(e);
            report("joins","SMP Discord: "+joins+". Bot benötigt Server verwalten; alternativ unter Servereinstellungen > Systemnachrichten abschalten.",true,force);
        }
        List<String> states=new ArrayList<>();states.add(joins);
        try{
            JsonArray all=api.channels();String parent=chatsCategory(all,layout.remembered("category-chats"));
            if(parent.isBlank())throw new IllegalStateException("Kategorie Chats noch nicht gefunden");
            layout.remember("category-chats",parent);
            for(Spec spec:SPECS)try{
                JsonObject forum=ensure(all,spec,parent,api);
                removeArchive(all,spec,parent,forum,api);
                String key=SmpDiscordLayout.ROOT+".forum109."+spec.key();
                if(!bridge.state.getBoolean(key)){bridge.state.set(key,true);bridge.save();layout.nextOrder=0;}
                String message=spec.name()+": Forum (Typ 15), ID "+SmpDiscordLayout.id(forum);
                states.add(message);report(spec.key(),"SMP "+message+" – Tags und Post-Rechte bestätigt.",false,force);
            }catch(Exception e){
                String message=spec.name()+": "+SmpDiscordLayout.diagnostic(e);
                states.add(message);report(spec.key(),"SMP Forum "+message+". Bot-Rechte prüfen. Nicht bestätigte Kanaländerungen werden nicht erzwungen.",true,force);
            }
            // Remove only Discord-generated join messages from the verified general channel.
            // No ordinary messages, boosts or posts are ever deleted.
            try{
                JsonObject general=SmpDiscordLayout.unique(all,"general",0,parent,false);
                if(general!=null&&SmpDiscordLayout.type(general)==0){
                    String channel=SmpDiscordLayout.id(general);
                    List<String> old=DiscordApi112.joinMessages(api.recentMessages(channel),channel);
                    int removed=0;for(String msg:old.subList(0,Math.min(20,old.size()))){api.deleteJoin(channel,msg);removed++;}
                    if(!old.isEmpty()||force)report("cleanup","SMP Discord: "+removed+" automatische Beitrittsmeldungen aus general entfernt.",false,force);
                }
            }catch(Exception e){report("cleanup","SMP Discord: Alte Beitrittsmeldungen nicht vollständig entfernt: "+SmpDiscordLayout.diagnostic(e),true,force);}
            if(force){layout.nextOrder=0;try{order();}catch(Exception e){report("order","SMP Forum-Reihenfolge: "+SmpDiscordLayout.diagnostic(e),true,true);}}
        }catch(Exception e){
            String issue="Foren: "+SmpDiscordLayout.diagnostic(e);states.add(issue);
            report("layout","SMP "+issue,true,force);
        }
        lastStatus=String.join(" | ",states);
    }
    static List<String> currentOrder(JsonArray all,String parent){
        List<JsonObject> found=new ArrayList<>();
        for(JsonElement e:all){JsonObject c=e.getAsJsonObject();if(SmpDiscordLayout.parent(c).equals(parent)&&Set.of(0,5,15,16).contains(SmpDiscordLayout.type(c)))found.add(c);}
        found.sort(Comparator.comparingInt((JsonObject c)->number(c,"position")).thenComparing(SmpDiscordLayout::id));
        return found.stream().map(SmpDiscordLayout::id).toList();
    }
    static List<String> targetOrder(List<String> old,List<String> managed,List<String> archived){
        List<String> next=new ArrayList<>();
        for(String id:managed)if(old.contains(id)&&!next.contains(id))next.add(id);
        for(String id:old)if(!next.contains(id)&&!archived.contains(id))next.add(id);
        for(String id:archived)if(old.contains(id)&&!next.contains(id))next.add(id);
        return next;
    }
    void order(){
        String parent=layout.remembered("category-chats");if(parent.isBlank())return;
        DiscordApi112 api=DiscordApi112.connect(liveJda());
        JsonArray all=api.channels();
        List<String> old=currentOrder(all,parent);
        // Older JDA does not cache forum channels; use the raw Discord channel ordering API.
        if(SPECS.stream().noneMatch(s->select(all,s,parent,FORUM)!=null)){
            if(bridge.guild!=null)layout.orderText("chats",List.of("general","feedback","item-ideas","off-topic"));return;
        }
        List<String> managed=List.of("general","feedback","item-ideas","off-topic").stream().map(layout::remembered).toList();
        List<String> archives=SPECS.stream().map(s->layout.remembered(s.key()+"-archive")).filter(s->!s.isBlank()).toList();
        List<String> target=targetOrder(old,managed,archives);
        if(target.equals(old))return;
        JsonArray payload=new JsonArray();
        for(int i=0;i<target.size();i++){JsonObject o=new JsonObject();o.addProperty("id",target.get(i));o.addProperty("position",i);payload.add(o);}
        api.order(payload);
    }
}
