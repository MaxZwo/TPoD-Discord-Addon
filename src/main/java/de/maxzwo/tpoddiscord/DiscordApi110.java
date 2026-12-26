package de.maxzwo.tpoddiscord;

import com.google.gson.*;
import java.util.Set;
import github.scarsz.discordsrv.dependencies.jda.internal.requests.*;
import github.scarsz.discordsrv.dependencies.jda.api.utils.data.DataObject;
import github.scarsz.discordsrv.dependencies.okhttp3.HttpUrl;

/** Use v10 for newly introduced Discord features, with DiscordSRV's existing authentication and rate limiter. */
final class DiscordApi110 {
    // JDA 4 constructs the final URL by appending the compiled path to its v8 base URL.
    // OkHttp normalizes the relative reference before sending it. No token handling or second client.
    static final Set<String> ROUTES=Set.of("guilds/{guild_id}","guilds/{guild_id}/channels","channels/{channel_id}");
    static Route route(Method method,String template){
        if(!ROUTES.contains(template))throw new IllegalArgumentException("Unzulässige Discord-Route");
        String base=Requester.DISCORD_API_PREFIX;
        String prefix=base.endsWith("/api/v10/")?"":"../v10/";
        Route r=Route.custom(method,prefix+template);
        // Ensure the exact installed JDA base and URL normalization lead only to Discord's v10 endpoint.
        String example=template.replace("{guild_id}","123456789012345678").replace("{channel_id}","123456789012345678");
        HttpUrl url=HttpUrl.parse(base+r.compile("123456789012345678").getCompiledRoute());
        if(url==null||!url.toString().equals("https://discord.com/api/v10/"+example))throw new IllegalStateException("Discord API v10 Route nicht verfügbar");
        return r;
    }
    static Route get(String template){return route(Method.GET,template);}
    static Route patch(String template){return route(Method.PATCH,template);}
    static Route post(String template){return route(Method.POST,template);}
    static final int SUPPRESS_JOIN=1, SUPPRESS_WAVE=1<<3;
    static int joinFlags(int flags){return flags|SUPPRESS_JOIN|SUPPRESS_WAVE;}
    static boolean community(JsonObject guild){
        JsonElement list=guild.get("features");
        if(list==null||!list.isJsonArray())throw new IllegalStateException("Discord lieferte keine Community-Informationen");
        for(JsonElement feature:list.getAsJsonArray())if(feature.getAsString().equals("COMMUNITY"))return true;
        return false;
    }
    static boolean validGuild(JsonObject guild,String expected){return guild!=null&&guild.has("id")&&expected.equals(guild.get("id").getAsString());}
    static JsonObject suppressionPatch(JsonObject guild){
        if(!guild.has("system_channel_flags")||guild.get("system_channel_flags").isJsonNull())throw new IllegalStateException("Discord lieferte keine Systemnachrichten-Einstellungen");
        int current=guild.get("system_channel_flags").getAsInt();
        JsonObject patch=new JsonObject();if(current!=joinFlags(current))patch.addProperty("system_channel_flags",joinFlags(current));return patch;
    }
    static JsonArray guildChannels(DiscordBridge640 bridge){
        return new RestActionImpl<JsonArray>(bridge.attached,get("guilds/{guild_id}/channels").compile(bridge.guildId),
            (DataObject)null,(r,q)->JsonParser.parseString(r.getArray().toString()).getAsJsonArray()).complete();
    }
}
