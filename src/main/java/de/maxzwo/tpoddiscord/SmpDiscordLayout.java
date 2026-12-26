package de.maxzwo.tpoddiscord;

import java.util.*;
import com.google.gson.*;
import github.scarsz.discordsrv.dependencies.jda.api.Permission;
import github.scarsz.discordsrv.dependencies.jda.api.utils.data.DataObject;
import github.scarsz.discordsrv.dependencies.jda.internal.requests.*;

/**
 * One-time, idempotent SMP layout migration. Never uses main-server snowflakes,
 * deletes only explicitly requested obsolete channels, and creates channels with final permissions.
 */
final class SmpDiscordLayout {
    static final String ROOT="smp-layout103";
    enum Access { CATEGORY, READ, ANNOUNCE, CHAT, VOICE, COUNTER, TEAM }
    record CategorySpec(String key,String name) {}
    record ChannelSpec(String key,String category,String name,int type,Access access) {}
    static final List<CategorySpec> CATEGORIES=List.of(
        new CategorySpec("information","📜 Informationen"),
        new CategorySpec("online","🎮 In Minecraft online"),
        new CategorySpec("chats","🗨️ Chats"),
        new CategorySpec("support","🎫 Ticket-Support"),
        new CategorySpec("meetings","📞 Besprechungen"),
        new CategorySpec("voice","📢 Voice-Chat")
    );
    static final List<ChannelSpec> CHANNELS=List.of(
        new ChannelSpec("welcome","information","willkommen",0,Access.READ),
        new ChannelSpec("team","information","serverteam",0,Access.READ),
        new ChannelSpec("announcements","information","ankündigungen",5,Access.ANNOUNCE),
        new ChannelSpec("updates","information","updates",5,Access.ANNOUNCE),
        new ChannelSpec("team-updates","information","team-updates",5,Access.ANNOUNCE),
        new ChannelSpec("giveaways","information","giveaways",0,Access.ANNOUNCE),
        new ChannelSpec("ip","online","🌐 IP: SMP.TPoD-minecraft.de",2,Access.COUNTER),
        new ChannelSpec("players","online","🌍 SMP: 0 Spieler",2,Access.COUNTER),
        new ChannelSpec("general","chats","🌐general",0,Access.CHAT),
        new ChannelSpec("feedback","chats","📝feedback",0,Access.CHAT),
        new ChannelSpec("item-ideas","chats","💡projektideen",0,Access.CHAT),
        new ChannelSpec("off-topic","chats","💬off-topic",0,Access.CHAT),
        new ChannelSpec("tickets","support","📝ticket-support",0,Access.READ),
        new ChannelSpec("voice-hours","support","🕛voice-support-zeiten",0,Access.ANNOUNCE),
        new ChannelSpec("waiting","support","🔒warte-auf-hilfe",2,Access.VOICE),
        new ChannelSpec("team-chat","meetings","teamchat",0,Access.TEAM),
        new ChannelSpec("lounge-1","voice","Voice-Chat I",2,Access.VOICE),
        new ChannelSpec("lounge-2","voice","Voice-Chat II",2,Access.VOICE),
        new ChannelSpec("lounge-3","voice","Voice-Chat III",2,Access.VOICE),
        new ChannelSpec("lounge-4","voice","Voice-Chat IV",2,Access.VOICE),
        new ChannelSpec("lounge-5","voice","Voice-Chat V",2,Access.VOICE),
        new ChannelSpec("lounge-6","voice","Voice-Chat VI",2,Access.VOICE),
        new ChannelSpec("lounge-7","voice","Voice-Chat VII",2,Access.VOICE)
    );
    static final Map<String,String> REMOVED=Map.of("smp","🌍smp","threads","📄threads","trade","💰handel","shops","💳shop-werbung","events","📣spieler-events","prices","📈preis-abfrage");
    static final String COMPLETE=ROOT+".complete106";
    final DiscordBridge640 bridge;
    final SmpDiscordForums forums;
    long nextAttempt,nextOrder,next115,next117,next118;
    boolean avatarPending;long nextAvatar;

    SmpDiscordLayout(DiscordBridge640 bridge){this.bridge=bridge;this.forums=new SmpDiscordForums(this);}

    static final long VIEW=Permission.VIEW_CHANNEL.getRawValue(),
        WRITE=Permission.MESSAGE_WRITE.getRawValue(), HISTORY=Permission.MESSAGE_READ.getRawValue(),
        CONNECT=Permission.VOICE_CONNECT.getRawValue(), SPEAK=Permission.VOICE_SPEAK.getRawValue(),
        ATTACH=Permission.MESSAGE_ATTACH_FILES.getRawValue(), EMBED=Permission.MESSAGE_EMBED_LINKS.getRawValue(),
        REACT=Permission.MESSAGE_ADD_REACTION.getRawValue();
    // Discord's thread permission bits are not in the older JDA enum bundled
    // by DiscordSRV 1.30.5; default server thread permissions remain untouched.
    static final long CHAT=VIEW|WRITE|HISTORY|ATTACH|EMBED|REACT;
    static JsonArray rights(String everyone,String verified,String bot,Collection<String> publishers,Access access){
        JsonArray out=new JsonArray();
        long deny=VIEW;
        if(access==Access.COUNTER)deny|=CONNECT|SPEAK;
        if(access==Access.READ||access==Access.ANNOUNCE||access==Access.TEAM)deny|=WRITE;
        out.add(DiscordCommunity644.allow(everyone,0,0,deny));
        long allow=VIEW, blocked=0;
        switch(access){
            case CATEGORY -> allow|=HISTORY;
            case READ, ANNOUNCE -> {allow|=HISTORY|REACT;blocked|=WRITE;}
            case CHAT -> allow=CHAT;
            case TEAM -> {allow=0;blocked=VIEW|WRITE;}
            case VOICE -> allow|=CONNECT|SPEAK;
            case COUNTER -> blocked|=CONNECT|SPEAK;
        }
        out.add(DiscordCommunity644.allow(verified,0,allow,blocked));
        if(access==Access.ANNOUNCE||access==Access.TEAM)for(String role:new TreeSet<>(publishers))
            if(!role.equals(everyone)&&!role.equals(verified))out.add(DiscordCommunity644.allow(role,0,CHAT,0));
        long botAllow=VIEW|Permission.MANAGE_CHANNEL.getRawValue();
        if(access==Access.VOICE||access==Access.COUNTER||access==Access.CATEGORY)botAllow|=CONNECT|SPEAK;
        if(access==Access.READ||access==Access.CHAT||access==Access.ANNOUNCE||access==Access.TEAM)botAllow|=WRITE|HISTORY|EMBED|REACT|Permission.MESSAGE_MANAGE.getRawValue();
        out.add(DiscordCommunity644.allow(bot,1,botAllow,0));
        return out;
    }
    static String id(JsonObject obj){return obj.get("id").getAsString();}
    static String parent(JsonObject obj){JsonElement p=obj.get("parent_id");return p==null||p.isJsonNull()?"":p.getAsString();}
    static String name(JsonObject obj){return obj.get("name").getAsString();}
    static int type(JsonObject obj){return obj.get("type").getAsInt();}
    static String normalized(String text){return text.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]","");}
    static boolean sameName(String a,String b){return normalized(a).equals(normalized(b));}
    static int actualType(int target,boolean community){return target==5&&!community?0:target;}
    static boolean equivalentType(int existing,int wanted){return existing==wanted||(existing==0||existing==5)&&(wanted==0||wanted==5);}
    static JsonObject byId(JsonArray channels,String id){
        if(id==null||id.isBlank())return null;
        for(JsonElement e:channels){JsonObject c=e.getAsJsonObject();if(id.equals(id(c)))return c;}
        return null;
    }
    static JsonObject unique(JsonArray channels,String target,Integer kind,String category,boolean anywhere){
        List<JsonObject> found=new ArrayList<>();
        for(JsonElement e:channels){JsonObject c=e.getAsJsonObject();
            if(sameName(name(c),target)&&(kind==null||equivalentType(type(c),kind))&&(anywhere||parent(c).equals(category)))found.add(c);
        }
        if(found.size()>1)throw new IllegalStateException("Mehrdeutiger SMP-Kanal: "+target);
        return found.isEmpty()?null:found.getFirst();
    }
    JsonArray fetch(){return DiscordApi110.guildChannels(bridge);}
    void backup(JsonObject original){
        String key=ROOT+".original."+id(original);
        if(!bridge.state.contains(key)){bridge.state.set(key,original.toString());bridge.save();}
    }
    void remember(String key,String id){
        String path=ROOT+".ids."+key;
        if(!id.equals(bridge.state.getString(path))){bridge.state.set(path,id);bridge.save();}
    }
    String remembered(String key){return bridge.state.getString(ROOT+".ids."+key,"");}
    JsonArray rights(Access access){
        Set<String> publishers=new HashSet<>();
        for(String rank:access==Access.TEAM?DiscordAddon.SENIOR:List.of("admin","inhaber")){String id=bridge.roles.get(rank);if(id!=null)publishers.add(id);}
        return rights(bridge.guildId,bridge.verifiedId,bridge.guild.getSelfMember().getId(),publishers,access);
    }
    static Map<String,String> comparable(JsonArray a){
        Map<String,String> out=new TreeMap<>();
        if(a!=null)for(JsonElement e:a){JsonObject o=e.getAsJsonObject();out.put(o.get("id").getAsString(),o.get("type").getAsString()+":"+DiscordGate650.bits(o,"allow")+":"+DiscordGate650.bits(o,"deny"));}
        return out;
    }
    JsonObject create(JsonArray channels,String name,int type,String parent,Access access){
        JsonObject payload=new JsonObject();payload.addProperty("name",name);payload.addProperty("type",type);
        if(!parent.isBlank())payload.addProperty("parent_id",parent);
        payload.add("permission_overwrites",rights(access));
        JsonObject created=bridge.community.rest(Route.post("guilds/{guild_id}/channels"),payload,bridge.guildId);
        channels.add(created);return created;
    }
    JsonObject adapt(JsonObject c,String target,String parent,int wanted,Access access,boolean keepName){
        if(!equivalentType(type(c),wanted)&&!(wanted==15&&type(c)==0))
            throw new IllegalStateException("SMP-Kanaltyp passt nicht: "+target);
        JsonObject update=new JsonObject();
        if(!keepName&&!name(c).equals(target))update.addProperty("name",target);
        if(wanted!=4&&!parent(c).equals(parent))update.addProperty("parent_id",parent);
        // Existing text/forum/announcement channels retain their type and contents.
        JsonArray rules=rights(access);
        if(!comparable(c.getAsJsonArray("permission_overwrites")).equals(comparable(rules)))update.add("permission_overwrites",rules);
        if(!update.entrySet().isEmpty()){
            backup(c);JsonObject r=bridge.community.rest(Route.patch("channels/{channel_id}"),update,id(c));
            // Keep the in-memory snapshot consistent for the same migration pass.
            for(var e:r.entrySet())c.add(e.getKey(),e.getValue());
        }
        return c;
    }
    JsonObject category(JsonArray channels,CategorySpec spec){
        String saved=remembered("category-"+spec.key());
        if(saved.isBlank()&&spec.key().equals("voice"))saved=Discord640.plugin.cfg.getString("voice-category-id","");
        JsonObject c=byId(channels,saved);
        if(c==null)c=unique(channels,spec.name(),4,"",true);
        if(c==null&&spec.key().equals("voice"))c=unique(channels,"📢 Laberecken",4,"",true);
        if(c==null&&spec.key().equals("support"))c=unique(channels,"🤝 Support-Ecke",4,"",true);
        if(c==null&&spec.key().equals("support"))c=unique(channels,"🤝Support",4,"",true);
        if(c==null&&spec.key().equals("chats"))c=unique(channels,"Textkanäle",4,"",true);
        if(c==null)c=create(channels,spec.name(),4,"",Access.CATEGORY);
        else {
            // A broadening of a genuinely private category could leak synced, unrelated
            // child channels. Existing public/verified categories and empty categories
            // are safe; otherwise leave category unchanged and report the conflict.
            JsonArray old=c.getAsJsonArray("permission_overwrites");
            boolean visible=DiscordGate650.publicView(old,bridge.guildId,bridge.guild.getPublicRole().getPermissionsRaw());
            if(old!=null)for(JsonElement item:old){JsonObject o=item.getAsJsonObject();if(bridge.verifiedId.equals(o.get("id").getAsString())&&(DiscordGate650.bits(o,"allow")&VIEW)!=0)visible=true;}
            boolean hasChildren=false;
            for(JsonElement item:channels){JsonObject child=item.getAsJsonObject();if(parent(child).equals(id(c))){hasChildren=true;break;}}
            if(!visible&&hasChildren)throw new IllegalStateException("Private Kategorie "+name(c)+" enthält Kanäle; bitte Freigaben prüfen");
            c=adapt(c,spec.name(),"",4,Access.CATEGORY,false);
        }
        remember("category-"+spec.key(),id(c));
        return c;
    }
    JsonObject channel(JsonArray channels,ChannelSpec spec,String category,boolean community){
        if(spec.access()==Access.TEAM)return ensureTeamChat118(channels,category);
        SmpDiscordForums.Spec forum=SmpDiscordForums.spec(spec.key());
        if(forum!=null)return forums.ensure(channels,forum,category);

        String assigned=remembered(spec.key());
        if(spec.key().equals("team"))assigned=Discord640.config.getString("team-overview.channel-id","");
        if(spec.key().equals("tickets"))assigned=bridge.ticketChannelId;
        if(spec.key().equals("giveaways"))assigned=SmpGiveaways114.CHANNEL_ID;
        if(spec.key().equals("players"))assigned=Discord640.config.getString("statistics.total-channel-id",DiscordAddon.SMP_COUNTER);
        JsonObject c=byId(channels,assigned);
        int wanted=actualType(spec.type(),community);
        if(c==null&&spec.key().equals("players")&&!assigned.isBlank())throw new IllegalStateException("Zähler-ID "+assigned+" nicht in der SMP-Kanalliste; Bot dort direkt freigeben. Kein Ersatzkanal erstellt.");
        if(c==null&&(spec.key().equals("team")||spec.key().equals("tickets")||spec.key().equals("giveaways")))throw new IllegalStateException("Zugeordneter Panel-Kanal fehlt: "+spec.key());
        if(c==null)c=unique(channels,spec.name(),null,category,false);
        if(c==null&&spec.key().equals("players"))c=uniqueDynamic(channels,category,true);
        if(c==null&&spec.key().equals("waiting"))c=uniqueDynamic(channels,category,false);
        if(c==null&&spec.key().startsWith("lounge-"))c=unique(channels,legacyLounge(spec.name()),2,category,false);
        if(c==null&&(spec.key().equals("general")||spec.key().equals("lounge-1")))c=unique(channels,"Allgemein",wanted,category,false);
        Access access=spec.key().equals("waiting")&&!SmpSupportHours.open(java.time.ZonedDateTime.now())?Access.COUNTER:spec.access();
        String target=spec.key().equals("waiting")?SmpSupportHours.name(SmpSupportHours.open(java.time.ZonedDateTime.now())):spec.key().equals("players")?DiscordCommunity644.counterName(DiscordCommunity644.total):spec.name();
        if(c==null)c=create(channels,target,wanted,category,access);
        else if(spec.key().equals("players")||spec.key().equals("waiting")){
            if(type(c)!=2)throw new IllegalStateException("Zugeordneter Sprachkanal hat falschen Typ: "+id(c));
            // Remember the verified guild channel even if a subsequent edit is denied.
            remember(spec.key(),id(c));
            // The periodic dynamic updater owns name and permissions; do not queue
            // a blocking rename during layout migration (Discord limits channel names).
            if(!parent(c).equals(category)){JsonObject payload=new JsonObject();payload.addProperty("parent_id",category);backup(c);JsonObject r=bridge.community.rest(Route.patch("channels/{channel_id}"),payload,id(c));for(var e:r.entrySet())c.add(e.getKey(),e.getValue());}
        }else c=adapt(c,target,category,wanted,access,false);
        remember(spec.key(),id(c));
        return c;
    }
    static JsonObject uniqueDynamic(JsonArray channels,String category,boolean counter){
        List<JsonObject> found=new ArrayList<>();
        for(JsonElement value:channels){JsonObject c=value.getAsJsonObject();if(type(c)!=2||!parent(c).equals(category))continue;
            String name=normalized(name(c));
            if(counter?name.matches("smp[0-9]+spieler"):name.equals("warteaufhilfe"))found.add(c);}
        if(found.size()>1)throw new IllegalStateException("Mehrdeutiger SMP-Sprachkanal: "+(counter?"Online-Zähler":"Wartekanal"));
        return found.isEmpty()?null:found.getFirst();
    }
    void deleteTracked(JsonArray channels,JsonObject c,String label){
        backup(c);
        new RestActionImpl<Void>(bridge.attached,Route.delete("channels/{channel_id}").compile(id(c))).complete();
        channels.remove(c);
        bridge.state.set(ROOT+".removed104."+label,id(c));bridge.save();
    }
    void cleanup(JsonArray all,List<String> failures){
        for(var e:REMOVED.entrySet())try{
            JsonObject c=byId(all,remembered(e.getKey()));
            if(c==null)continue; // never delete an untracked or newly created same-named channel
            if(!sameName(name(c),e.getValue()))throw new IllegalStateException("Umbenannter Kanal wird nicht gelöscht: "+name(c));
            deleteTracked(all,c,e.getKey());
        }catch(Exception ex){failures.add(e.getValue()+": "+diagnostic(ex));}
        try{
            JsonObject c=byId(all,remembered("category-market"));if(c==null)return;
            if(type(c)!=4||!sameName(name(c),"💶Handel, Event & Media"))throw new IllegalStateException("Handelskategorie wurde verändert.");
            for(JsonElement item:all)if(parent(item.getAsJsonObject()).equals(id(c)))throw new IllegalStateException("Handelskategorie enthält noch nicht zugeordnete Kanäle.");
            deleteTracked(all,c,"category-market");
        }catch(Exception ex){failures.add("Handel, Event & Media: "+diagnostic(ex));}
    }
    void avatar(){
        if(bridge.state.getBoolean(ROOT+".avatar104")||avatarPending||System.currentTimeMillis()<nextAvatar)return;
        nextAvatar=System.currentTimeMillis()+300_000;avatarPending=true;
        try(var in=Discord640.plugin.getResource("smp-bot-avatar.png")){
            if(in==null)throw new IllegalStateException("SMP Bot-Avatar fehlt");
            // Discord bot profile PATCH does not return a user token; do not use
            // the older JDA AccountManagerImpl parser which expects one.
            JsonObject payload=new JsonObject();payload.addProperty("avatar","data:image/png;base64,"+Base64.getEncoder().encodeToString(in.readAllBytes()));
            JsonObject updated=bridge.community.rest(Route.patch("users/@me"),payload);
            if(!updated.has("avatar")||updated.get("avatar").isJsonNull())throw new IllegalStateException("Avatar nicht bestätigt");
            bridge.state.set(ROOT+".avatar104",true);bridge.save();
        }catch(Exception ex){bridge.warn("SMP Bot-Avatar: "+diagnostic(ex));}finally{avatarPending=false;}
    }
    void order(){
        if(System.currentTimeMillis()<nextOrder)return;nextOrder=System.currentTimeMillis()+60_000;
        try{
            var catOrder=bridge.guild.modifyCategoryPositions();var old=new ArrayList<>(catOrder.getCurrentOrder());var target=new ArrayList<>(old);
            var ordered=new ArrayList<github.scarsz.discordsrv.dependencies.jda.api.entities.Category>();
            for(String key:List.of("information","online","chats","support","meetings","voice")){
                String id=remembered("category-"+key);var c=id.isBlank()?null:bridge.guild.getCategoryById(id);if(c==null)return;ordered.add(c);
                if(key.equals("support")){var tickets=bridge.guild.getCategoryById(bridge.ticketCategoryId);if(tickets!=null&&!tickets.equals(c))ordered.add(tickets);}
            }
            // Verification may have its own category: show it before the ordinary layout.
            var verification=bridge.guild.getTextChannelById(bridge.channelId);
            var verificationCategory=verification==null?null:verification.getParent();
            if(verificationCategory!=null&&!ordered.contains(verificationCategory))ordered.add(0,verificationCategory);
            target.removeAll(ordered);target.addAll(0,ordered);
            // Preserve any unrelated categories, but keep Voice-Chat last.
            var lounge=ordered.getLast();target.remove(lounge);target.add(lounge);
            if(!old.equals(target)){Map<String,Integer> index=new HashMap<>();for(int i=0;i<target.size();i++)index.put(target.get(i).getId(),i);catOrder.sortOrder(Comparator.comparingInt(c->index.getOrDefault(c.getId(),Integer.MAX_VALUE))).complete();}
            orderText("information",List.of("welcome","team","announcements","updates","team-updates","giveaways"));
            forums.order();
            orderText("support",List.of("tickets","voice-hours"));
            orderText("meetings",List.of("team-chat"));
            orderVoice("online",List.of("ip","players"));
            orderVoice("voice",List.of("lounge-1","lounge-2","lounge-3","lounge-4","lounge-5","lounge-6","lounge-7"));
        }catch(Exception ex){bridge.warn("SMP Kanalreihenfolge: "+diagnostic(ex));}
    }
    void orderText(String cat,List<String> keys){
        var c=bridge.guild.getCategoryById(remembered("category-"+cat));if(c==null)return;
        var action=c.modifyTextChannelPositions();var old=new ArrayList<>(action.getCurrentOrder());var next=new ArrayList<>(old);
        List<String> ids=keys.stream().map(this::remembered).filter(x->!x.isBlank()).toList();
        var managed=old.stream().filter(x->ids.contains(x.getId())).sorted(Comparator.comparingInt(x->ids.indexOf(x.getId()))).toList();
        next.removeAll(managed);next.addAll(0,managed);
        if(!next.equals(old)){Map<String,Integer> idx=new HashMap<>();for(int i=0;i<next.size();i++)idx.put(next.get(i).getId(),i);action.sortOrder(Comparator.comparingInt(x->idx.getOrDefault(x.getId(),Integer.MAX_VALUE))).complete();}
    }
    void orderVoice(String cat,List<String> keys){
        var c=bridge.guild.getCategoryById(remembered("category-"+cat));if(c==null)return;
        var action=c.modifyVoiceChannelPositions();var old=new ArrayList<>(action.getCurrentOrder());var next=new ArrayList<>(old);
        List<String> ids=keys.stream().map(this::remembered).filter(x->!x.isBlank()).toList();
        var managed=old.stream().filter(x->ids.contains(x.getId())).sorted(Comparator.comparingInt(x->ids.indexOf(x.getId()))).toList();
        next.removeAll(managed);next.addAll(0,managed);
        if(!next.equals(old)){Map<String,Integer> idx=new HashMap<>();for(int i=0;i<next.size();i++)idx.put(next.get(i).getId(),i);action.sortOrder(Comparator.comparingInt(x->idx.getOrDefault(x.getId(),Integer.MAX_VALUE))).complete();}
    }
    static String diagnostic(Exception e){return e instanceof IllegalStateException&&e.getMessage()!=null?e.getMessage():DiscordSync647.error(e);}
    void reactions106(JsonArray all){
        String category=remembered("category-information");
        for(ChannelSpec spec:CHANNELS){
            if(!spec.category().equals("information"))continue;
            String saved=spec.key().equals("giveaways")?SmpGiveaways114.CHANNEL_ID:remembered(spec.key());
            JsonObject c=byId(all,saved);
            if(c==null&&!category.isBlank()&&!spec.key().equals("giveaways"))c=unique(all,spec.name(),0,category,false);
            if(c==null||!equivalentType(type(c),0))throw new IllegalStateException("Infokanal fehlt: "+spec.name());
            JsonArray old=c.getAsJsonArray("permission_overwrites"),next=old==null?new JsonArray():old.deepCopy();
            DiscordCommunity644.merge(next,bridge.verifiedId,0,REACT,0);
            if(!comparable(old).equals(comparable(next))){
                backup(c);JsonObject payload=new JsonObject();payload.add("permission_overwrites",next);
                bridge.community.rest(Route.patch("channels/{channel_id}"),payload,id(c));
            }
        }
        bridge.state.set(COMPLETE,true);bridge.save();
    }
    static boolean changelog(JsonObject c,String category){
        return c!=null&&!category.isBlank()&&category.equals(parent(c))&&Set.of(0,5).contains(type(c))&&sameName(name(c),"changelog");
    }
    void migration115(){
        long now=System.currentTimeMillis();if(now<next115)return;next115=now+60000;
        if(!bridge.guildId.equals(DiscordAddon.SMP_GUILD)||!Discord640.plugin.smp)return;
        if(bridge.state.getBoolean(ROOT+".changelog-removed115")&&bridge.state.getBoolean(ROOT+".giveaway-confirmed115")&&SmpGiveaways114.CHANNEL_ID.equals(remembered("giveaways")))return;
        try{
            DiscordApi112 api=DiscordApi112.connect(bridge.attached);JsonArray all=api.channels();
            String category=remembered("category-information");
            if(byId(all,category)==null){JsonObject c=unique(all,"📜 Informationen",4,"",true);if(c!=null)category=id(c);}
            if(!bridge.state.getBoolean(ROOT+".changelog-removed115")&&!category.isBlank()){
                JsonObject c=byId(all,remembered("changelog"));
                if(c!=null&&!changelog(c,category))throw new IllegalStateException("Gespeicherter Changelog-Kanal wurde extern verändert; keine automatische Löschung.");
                if(c==null)c=unique(all,"changelog",0,category,false);
                if(c!=null){if(!changelog(c,category))throw new IllegalStateException("Changelog-Kanal passt nicht zur Informationskategorie.");backup(c);api.deleteChannel(id(c));}
                bridge.state.set(ROOT+".changelog-removed115",true);bridge.state.set(ROOT+".ids.changelog",null);bridge.save();nextOrder=0;
            }
            JsonObject giveaway=byId(all,SmpGiveaways114.CHANNEL_ID);
            if(giveaway==null||!equivalentType(type(giveaway),0))throw new IllegalStateException("Giveaway-Kanal "+SmpGiveaways114.CHANNEL_ID+" fehlt oder ist kein Textkanal.");
            JsonArray old=giveaway.getAsJsonArray("permission_overwrites"),next=old==null?new JsonArray():old.deepCopy();
            // Keep unrelated channel overwrites. Ensure the bot can publish and verified users can read.
            for(JsonElement rule:rights(Access.ANNOUNCE)){JsonObject r=rule.getAsJsonObject();DiscordCommunity644.merge(next,r.get("id").getAsString(),r.get("type").getAsInt(),DiscordGate650.bits(r,"allow"),DiscordGate650.bits(r,"deny"));}
            if(!comparable(old).equals(comparable(next))){JsonObject change=new JsonObject();change.add("permission_overwrites",next);api.patchChannel(SmpGiveaways114.CHANNEL_ID,change);}
            remember("giveaways",SmpGiveaways114.CHANNEL_ID);bridge.state.set(ROOT+".giveaway-confirmed115",true);bridge.save();
        }catch(Exception ex){bridge.gate.notice("layout115:"+diagnostic(ex),"SMP Layout: "+diagnostic(ex));}
    }
    static String legacyLounge(String target){return target.replace("Voice-Chat ","Laberecke ");}
    /** Exact name, type, and parent checks prevent deleting a reused ID or another category's channel. */
    static boolean matching117(JsonObject c,int kind,Set<String> parents,Collection<String> names){
        return c!=null&&type(c)==kind&&parents.contains(parent(c))&&names.stream().anyMatch(n->sameName(name(c),n));
    }
    static JsonObject migrationChannel117(JsonArray all,String stored,int kind,Set<String> parents,List<String> names){
        JsonObject saved=byId(all,stored);
        if(saved!=null&&!matching117(saved,kind,parents,names))throw new IllegalStateException("Zugeordneter Kanal wurde verändert: "+names.getFirst());
        JsonObject found=null;
        for(JsonElement e:all){JsonObject c=e.getAsJsonObject();if(!matching117(c,kind,parents,names))continue;
            if(found!=null)throw new IllegalStateException("Mehrdeutiger SMP-Kanal: "+names.getFirst());found=c;}
        return found;
    }
    JsonObject migrationCategory117(JsonArray all,String key,String fallback,String... names){
        String stored=remembered("category-"+key);if(stored.isBlank())stored=fallback;
        return migrationChannel117(all,stored,4,Set.of(""),List.of(names));
    }
    void rename117(DiscordApi112 api,JsonObject c,String target){
        if(c==null||name(c).equals(target))return;
        backup(c);JsonObject change=new JsonObject();change.addProperty("name",target);
        JsonObject result=api.patchChannel(id(c),change);
        if(!id(c).equals(id(result))||!target.equals(name(result)))throw new IllegalStateException("Umbenennung nicht bestätigt: "+target);
        SmpDiscordForums.update(c,result);
    }
    void delete117(DiscordApi112 api,JsonArray all,JsonObject c){
        if(c==null)return;
        backup(c);api.deleteChannel(id(c));all.remove(c);
    }
    void migration117(){
        long now=System.currentTimeMillis();if(now<next117)return;next117=now+60000;
        if(!bridge.guildId.equals(DiscordAddon.SMP_GUILD)||!Discord640.plugin.smp||!bridge.guild.getId().equals(DiscordAddon.SMP_GUILD)||bridge.state.getBoolean(ROOT+".structure117"))return;
        try{
            DiscordApi112 api=DiscordApi112.connect(bridge.attached);JsonArray all=api.channels();
            JsonObject chats=migrationCategory117(all,"chats","","Chats","Textkanäle");
            JsonObject voice=migrationCategory117(all,"voice",Discord640.plugin.cfg.getString("voice-category-id",""),"📢 Laberecken","📢 Voice-Chat","Sprachkanäle");
            JsonObject meetings=migrationCategory117(all,"meetings","","Besprechungen");
            // If initial setup is still running, retry after the categories have been created.
            if(chats==null||voice==null||meetings==null)return;
            remember("category-chats",id(chats));remember("category-voice",id(voice));remember("category-meetings",id(meetings));
            rename117(api,voice,"📢 Voice-Chat");
            for(ChannelSpec spec:CHANNELS)if(spec.key().startsWith("lounge-")){
                JsonObject c=migrationChannel117(all,remembered(spec.key()),2,Set.of(id(voice)),List.of(spec.name(),legacyLounge(spec.name())));
                if(c!=null){rename117(api,c,spec.name());remember(spec.key(),id(c));}
            }
            JsonObject media=migrationChannel117(all,remembered("media"),0,Set.of(id(chats)),List.of("📺media"));
            delete117(api,all,media);bridge.state.set(ROOT+".ids.media",null);
            Set<String> parents=new HashSet<>(List.of(id(meetings),id(voice)));
            JsonObject support=migrationCategory117(all,"support","","Ticket-Support","Support-Ecke","Support");
            if(support!=null)parents.add(id(support));
            DiscordAddon addon=Discord640.plugin;
            JsonObject third=migrationChannel117(all,addon.voiceState.getString("fixed.5",""),2,parents,List.of("Team-Besprechung 3"));
            delete117(api,all,third);
            if(addon.voiceState.contains("fixed.5")){addon.voiceState.set("fixed.5",null);addon.saveVoice();}
            bridge.state.set(ROOT+".structure117",true);bridge.save();nextOrder=0;
            Discord640.plugin.getLogger().info("SMP Discord: Voice-Chat umbenannt; Media und Team-Besprechung 3 entfernt.");
        }catch(Exception ex){bridge.gate.notice("layout117:"+diagnostic(ex),"SMP Struktur-Update: "+diagnostic(ex));}
    }
    JsonObject ensureTeamChat118(JsonArray all,String category){
        if(byId(all,category)==null||type(byId(all,category))!=4)
            throw new IllegalStateException("Besprechungskategorie fehlt.");
        JsonObject c=migrationChannel117(all,remembered("team-chat"),0,Set.of(category),List.of("teamchat","team-chat"));
        if(c==null)c=create(all,"teamchat",0,category,Access.TEAM);
        // Remember before the general public-channel gate runs, including for previously public channels.
        remember("team-chat",id(c));
        c=adapt(c,"teamchat",category,0,Access.TEAM,false);
        String gateKey="verification-gate650."+id(c)+".public";
        if(bridge.state.getBoolean(gateKey)){bridge.state.set(gateKey,false);bridge.save();}
        return c;
    }
    void migration118(){
        long now=System.currentTimeMillis();if(now<next118)return;next118=now+60000;
        if(!bridge.guildId.equals(DiscordAddon.SMP_GUILD)||!Discord640.plugin.smp||!bridge.guild.getId().equals(DiscordAddon.SMP_GUILD))return;
        try{
            JsonArray all=fetch();
            JsonObject category=migrationCategory117(all,"meetings","","Besprechungen");
            if(category==null)return;
            remember("category-meetings",id(category));
            boolean first=remembered("team-chat").isBlank();
            ensureTeamChat118(all,id(category));
            if(first){nextOrder=0;Discord640.plugin.getLogger().info("SMP Discord: privater Teamchat ab Supporter eingerichtet.");}
            orderText("meetings",List.of("team-chat"));
        }catch(Exception ex){bridge.gate.notice("layout118:"+diagnostic(ex),"SMP Teamchat: "+diagnostic(ex));}
    }
    void refresh(){
        forums.refresh();migration115();migration117();migration118();
        if(bridge.state.getBoolean(COMPLETE)){order();avatar();return;}if(System.currentTimeMillis()<nextAttempt)return;
        nextAttempt=System.currentTimeMillis()+120_000;
        if(!bridge.guildId.equals(DiscordAddon.SMP_GUILD)||!Discord640.plugin.smp||!bridge.guild.getId().equals(DiscordAddon.SMP_GUILD))return;
        try{
            JsonArray all=fetch();if(bridge.state.getBoolean(ROOT+".complete105")){reactions106(all);order();avatar();return;}Map<String,String> categories=new LinkedHashMap<>();List<String> failures=new ArrayList<>();
            for(CategorySpec spec:CATEGORIES)try{JsonObject c=category(all,spec);categories.put(spec.key(),id(c));}catch(Exception e){failures.add(spec.name()+": "+diagnostic(e));}
            if(categories.containsKey("meetings")&&!bridge.state.getBoolean(ROOT+".meetings-ready105")){bridge.state.set(ROOT+".meetings-ready105",true);bridge.save();}
            boolean community=forums.community();
            for(ChannelSpec spec:CHANNELS)if(categories.containsKey(spec.category()))try{channel(all,spec,categories.get(spec.category()),community);}catch(Exception e){failures.add(spec.name()+": "+diagnostic(e));}
            cleanup(all,failures);
            // Sorting/avatar are independent of a single undeletable or ambiguous channel.
            order();avatar();
            if(!failures.isEmpty()){bridge.warn("SMP Discord-Kanalstruktur: "+String.join("; ",failures)+". Bei Discord 50001: Bot-Rolle in den betroffenen Sprachkanälen direkt zulassen (Kanäle ansehen, Verbinden, Kanäle verwalten). Erfolgreiche Kanäle bleiben gespeichert.");return;}
            // Existing fixed team voice channels remain in the recorded voice category.
            bridge.state.set(COMPLETE,true);bridge.save();order();avatar();
            Discord640.plugin.getLogger().info("SMP Discord-Kanalstruktur vervollständigt ("+CHANNELS.size()+" Kanäle, 6 Kategorien; vorhandene Nachrichten erhalten).");
        }catch(Exception e){
            String message=e instanceof IllegalStateException&&e.getMessage()!=null?e.getMessage():DiscordSync647.error(e);
            bridge.warn("SMP Discord-Kanalstruktur noch nicht vollständig: "+message+". Bot-Rechte und Kanalnamen prüfen.");
        }
    }
}
