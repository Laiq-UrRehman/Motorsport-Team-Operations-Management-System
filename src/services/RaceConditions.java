package services;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.bson.Document;

final class RaceConditions {
    private static final Document data=load();
    private static Document load() {
        try(var in=RaceConditions.class.getResourceAsStream("/race-conditions.json")) {
            return Document.parse(new String(in.readAllBytes(),StandardCharsets.UTF_8));
        } catch(IOException e) { throw new UncheckedIOException(e); }
    }

    static void apply(History book) {
        for(var race:book.rows("races")) {
            var info=data.get(race.get("id").toString(),Document.class);
            String weather=info.getString("weather");
            race.append("Weather",weather).append("WeatherSource",info.getString("source"));
            var changes=info.get("changes",Document.class);
            var last=new HashMap<String,String>();
            var stops=new ArrayList<>(book.event("stops",race));
            stops.sort(Comparator.comparingInt(s->s.getInteger("Stop")));
            for(var stop:stops) {
                String name=stop.getString("Driver");
                var laps=changes.get(name,Document.class);
                var pair=laps==null?null:laps.getList(stop.get("Lap").toString(),String.class);
                String before,after;
                if(pair!=null) {
                    before=pair.getFirst();
                    after=pair.getLast();
                } else {
                    boolean rain=weather.matches("^(Rain|Showers|Drizzle|Thunderstorms).*");
                    before=last.getOrDefault(name,rain?"Intermediate":name.hashCode()%2==0?"Soft":"Medium");
                    after=rain?"Intermediate":before.equals("Hard")?"Medium":"Hard";
                }
                last.put(name,after);
                stop.append("Off",before).append("On",after).append("Simulated",pair==null);
            }
        }
    }
}
