package services;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.bson.Document;

public final class History {
    public static final int FIRST = 2012, LAST = 2026;
    public final int year;
    private final Document data;
    private final Map<String,String> mainTeams=new HashMap<>();
    private final Workshop workshop;
    private static Document readSeason(int year) throws IOException {
        try (var in = History.class.getResourceAsStream("/f1/" + year + ".json")) {
            if (in == null) throw new IOException("Missing season " + year);
            return Document.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    public static List<Document> circuitHistory(String circuit) throws IOException {
        var races=new ArrayList<Document>();
        for(int year=LAST;year>=FIRST;year--) {
            var season=readSeason(year);
            var events=season.getList("races",Document.class);
            for(var race:events.reversed()) {
                if(!circuit.equals(race.get("Circuit")))continue;
                var summary=new Document(race).append("Year",year);
                season.getList("entries",Document.class).stream()
                        .filter(e->race.get("id").equals(e.get("race")) && Integer.valueOf(1).equals(e.get("Result")))
                        .findFirst().ifPresent(w->summary.append("Driver",w.get("Driver")).append("Team",w.get("Team")));
                races.add(summary);
            }
        }
        return races;
    }

    public History(int year) throws IOException {
        this.year=year;
        data=readSeason(year);
        var starts=new HashMap<String,Map<String,Integer>>();
        for(var entry:rows("entries")) {
            var counts=starts.computeIfAbsent(entry.getString("Driver"),k->new LinkedHashMap<>());
            int started=Set.of("DNS","DNP","DNQ").contains(entry.get("Result"))?0:1;
            counts.merge(entry.getString("Team"),started,Integer::sum);
        }
        starts.forEach((driver,counts)->mainTeams.put(driver,Collections.max(counts.entrySet(),Map.Entry.comparingByValue()).getKey()));
        RaceConditions.apply(this);
        workshop = new Workshop(this,year);
    }
    public String mainTeam(String driver) { return mainTeams.get(driver); }
    public String credit() {
        return data.getString("credit")+"\n"+data.getString("source")+"\n"+data.getString("license")+"\n\nWeather and tyre stints · OpenF1, FastF1 via Kaggle (akashrane2609 and quantumkaze)\nWeather estimates · Open-Meteo historical data, CC BY 4.0 · https://open-meteo.com · start times via Jolpica F1\nUnmatched tyre changes are simulated.";
    }
    public List<Document> rows(String table) { return data.containsKey(table) ? data.getList(table, Document.class) : workshop.rows(table); }
    public List<Document> event(String table, Document race) {
        return rows(table).stream().filter(row -> row.get("race").equals(race.get("id"))).toList();
    }
    public String distance(Document race) {
        return race.get("Laps")+" laps   ·   "+race.get("Km")+" km";
    }
}
