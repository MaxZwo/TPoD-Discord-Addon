package de.maxzwo.tpoddiscord;

import com.google.gson.*;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import github.scarsz.discordsrv.dependencies.jda.api.JDA;
import github.scarsz.discordsrv.dependencies.jda.api.entities.Guild;

/** Native Discord v10 REST for forum repair, independent of the legacy JDA route builder. */
final class DiscordApi112 {
    private static final HttpClient HTTP=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8))
        .followRedirects(HttpClient.Redirect.NEVER).version(HttpClient.Version.HTTP_1_1).build();
    private static volatile long rateLimitUntil;
    static final String BASE="https://discord.com/api/v10/";
    static final String GUILD=DiscordAddon.SMP_GUILD;
    record Reply(int status,String body,String retryAfter){}
    interface Exchange {Reply send(HttpRequest r)throws Exception;}
    final String authorization;final Exchange exchange;
    DiscordApi112(String token,Exchange exchange){
        if(token==null||token.isBlank()||token.indexOf('\n')>=0||token.indexOf('\r')>=0)throw new IllegalStateException("DiscordSRV-Bot-Anmeldung fehlt");
        authorization=token.startsWith("Bot ")?token:"Bot "+token;
        this.exchange=exchange;
    }
    static DiscordApi112 connect(JDA jda){
        if(jda==null||jda.getGuildById(GUILD)==null)throw new IllegalStateException("Bot ist nicht mit dem SMP-Discord verbunden");
        return new DiscordApi112(jda.getToken(),r->{var response=HTTP.send(r,HttpResponse.BodyHandlers.ofString(java.nio.charset.StandardCharsets.UTF_8));return new Reply(response.statusCode(),response.body(),response.headers().firstValue("Retry-After").orElse(""));});
    }
    static String id(String value){if(value==null||!value.matches("[0-9]{15,22}"))throw new IllegalArgumentException("Ungültige Discord-ID");return value;}
    static String guildPath(){return "guilds/"+GUILD;}
    static String channel(String id){return "channels/"+id(id);}
    static boolean allowed(String method,String path){
        if(path.matches("applications/[0-9]{15,22}/"+guildPath()+"/commands"))return Set.of("GET","POST").contains(method);
        if(path.equals(guildPath()))return Set.of("GET","PATCH").contains(method);
        if(path.equals(guildPath()+"/channels"))return Set.of("GET","POST","PATCH").contains(method);
        if(path.matches("channels/[0-9]{15,22}"))return Set.of("GET","PATCH","DELETE").contains(method);
        if(path.matches("channels/[0-9]{15,22}/messages\\?limit=100"))return method.equals("GET");
        return path.matches("channels/[0-9]{15,22}/messages/[0-9]{15,22}")&&method.equals("DELETE");
    }
    static String diagnostic(int status,JsonElement json){
        String code="",description="";
        if(json!=null&&json.isJsonObject()){
            var o=json.getAsJsonObject();
            if(o.has("code")&&o.get("code").isJsonPrimitive()&&o.get("code").getAsString().matches("[0-9]{1,9}"))code=" / Discord "+o.get("code").getAsString();
            if(o.has("errors")&&o.get("errors").isJsonObject()){
                List<String> fields=new ArrayList<>();errorFields(o.getAsJsonObject("errors"),"",fields);
                if(!fields.isEmpty())description=" / Felder: "+String.join(", ",fields.subList(0,Math.min(8,fields.size())));
            }
        }
        // Never log arbitrary response messages or request headers.
        return "HTTP "+status+code+description+switch(status){case 401->" (Bot-Anmeldung ungültig)";case 403->" (Bot-Berechtigung fehlt)";case 404->" (Ressource fehlt)";case 429->" (Rate-Limit)";default->"";};
    }
    static void errorFields(JsonObject o,String prefix,List<String> fields){
        for(var e:o.entrySet()){
            String k=e.getKey();if(!k.matches("[A-Za-z0-9_]{1,64}"))continue;
            if(k.equals("_errors")){if(!prefix.isEmpty())fields.add(prefix);continue;}
            if(e.getValue().isJsonObject())errorFields(e.getValue().getAsJsonObject(),prefix.isEmpty()?k:prefix+"."+k,fields);
        }
    }
    JsonElement request(String method,String path,JsonElement payload){
        if(!allowed(method,path))throw new IllegalArgumentException("Unzulässiger Discord-Endpunkt");
        if(System.currentTimeMillis()<rateLimitUntil)throw new IllegalStateException("Discord API wartet auf Rate-Limit");
        HttpRequest request=HttpRequest.newBuilder(URI.create(BASE+path)).timeout(Duration.ofSeconds(15))
            .header("Authorization",authorization).header("User-Agent","DiscordBot (https://smp.tpod-minecraft.de, TPoD-1.0.17)")
            .header("Content-Type","application/json")
            .method(method,payload==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(payload.toString(),java.nio.charset.StandardCharsets.UTF_8)).build();
        Reply r;
        try{r=exchange.send(request);}
        catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException("Discord API-Anfrage abgebrochen");}
        catch(Exception e){throw new IllegalStateException("Discord API-Verbindung: "+e.getClass().getSimpleName());}
        JsonElement parsed=JsonNull.INSTANCE;
        if(r.body()!=null&&!r.body().isBlank())try{parsed=JsonParser.parseString(r.body());}catch(JsonParseException ignored){}
        if(r.status()==429){
            double seconds=60;
            try{seconds=parsed.isJsonObject()&&parsed.getAsJsonObject().has("retry_after")?parsed.getAsJsonObject().get("retry_after").getAsDouble():Double.parseDouble(r.retryAfter());}catch(Exception ignored){}
            if(!Double.isFinite(seconds)||seconds<0)seconds=60;
            rateLimitUntil=System.currentTimeMillis()+(long)Math.min(86_400_000,Math.max(1000,Math.ceil(seconds*1000)));
        }
        if(r.status()<200||r.status()>=300)throw new IllegalStateException(diagnostic(r.status(),parsed));
        if(!method.equals("DELETE")&&parsed.isJsonNull()&&r.status()!=204)throw new IllegalStateException("Discord API lieferte keine JSON-Antwort");
        return parsed;
    }
    JsonObject guild(){JsonObject g=request("GET",guildPath(),null).getAsJsonObject();if(!DiscordApi110.validGuild(g,GUILD))throw new IllegalStateException("Falscher SMP-Discord");return g;}
    JsonObject patchGuild(JsonObject body){return request("PATCH",guildPath(),body).getAsJsonObject();}
    String commandsPath(String application){return "applications/"+id(application)+"/"+guildPath()+"/commands";}
    JsonArray commands(String application){return request("GET",commandsPath(application),null).getAsJsonArray();}
    JsonObject upsertCommand(String application,JsonObject body){return request("POST",commandsPath(application),body).getAsJsonObject();}
    JsonArray channels(){return request("GET",guildPath()+"/channels",null).getAsJsonArray();}
    JsonObject create(JsonObject body){return request("POST",guildPath()+"/channels",body).getAsJsonObject();}
    JsonObject patchChannel(String channel,JsonObject body){return request("PATCH",channel(channel),body).getAsJsonObject();}
    void deleteChannel(String id){request("DELETE",channel(id),null);}
    void order(JsonArray body){request("PATCH",guildPath()+"/channels",body);}
    JsonArray recentMessages(String channel){return request("GET",channel(channel)+"/messages?limit=100",null).getAsJsonArray();}
    void deleteJoin(String channel,String message){request("DELETE",channel(channel)+"/messages/"+id(message),null);}
    static List<String> joinMessages(JsonArray messages,String channel){
        List<String> ids=new ArrayList<>();
        for(JsonElement e:messages)if(e.isJsonObject()){
            JsonObject m=e.getAsJsonObject();
            if(m.has("type")&&m.get("type").isJsonPrimitive()&&m.get("type").getAsInt()==7&&m.has("channel_id")&&channel.equals(m.get("channel_id").getAsString())&&m.has("id")&&m.get("id").getAsString().matches("[0-9]{15,22}"))ids.add(m.get("id").getAsString());
        }
        return ids;
    }
}
