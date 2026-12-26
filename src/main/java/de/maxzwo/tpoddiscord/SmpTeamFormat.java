package de.maxzwo.tpoddiscord;
import java.util.*;
final class SmpTeamFormat {
    record Row(String rank,String minecraft,String discord) {}
    static final List<String> RANKS=List.of("inhaber","admin","developer","moderator","supporter");
    static List<String> pages(Collection<Row> rows) {
        List<String> pages=new ArrayList<>();StringBuilder page=new StringBuilder();
        for(String rank:RANKS){
            List<Row> group=rows.stream().filter(r->rank.equals(r.rank())&&r.minecraft()!=null&&!r.minecraft().isBlank()&&r.discord()!=null&&r.discord().matches("[0-9]{15,22}"))
                .sorted(Comparator.comparing(Row::minecraft,String.CASE_INSENSITIVE_ORDER).thenComparing(Row::discord)).toList();
            if(group.isEmpty())continue;
            String heading="**"+DiscordAddon.label(rank)+"**\n";
            if(page.length()+heading.length()+1>1800){pages.add(page.toString().stripTrailing());page.setLength(0);}
            if(!page.isEmpty())page.append("\n");
            page.append(heading);
            for(Row r:group){
                String line="• "+DiscordCommunity644.escape(r.minecraft())+" (<@"+r.discord()+">)\n";
                if(page.length()+line.length()>1800){pages.add(page.toString().stripTrailing());page.setLength(0);page.append(heading);}
                page.append(line);
            }
        }
        if(!page.isEmpty())pages.add(page.toString().stripTrailing());
        if(pages.isEmpty())pages.add("Noch keine verifizierten Teammitglieder.");
        return List.copyOf(pages);
    }
}
