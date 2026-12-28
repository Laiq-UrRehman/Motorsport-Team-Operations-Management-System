package services;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class RaceConditionsTest {
    @Test void conditionsCoverEverySeasonAndStop() throws Exception {
        for(int year=History.FIRST;year<=History.LAST;year++) {
            var history=new History(year);
            for(var race:history.rows("races")) {
                assertTrue(race.getString("Weather").contains("°C"));
                assertFalse(race.getString("WeatherSource").isBlank());
            }
            for(var stop:history.rows("stops")) {
                assertFalse(stop.getString("Off").isBlank());
                assertFalse(stop.getString("On").isBlank());
                if(year<2018)assertTrue(stop.getBoolean("Simulated"));
            }
        }
    }

    @Test void austriaIncludesSameCompoundReplacement() throws Exception {
        var season=new History(2026);
        var race=season.rows("races").stream().filter(r->r.get("Race").equals("Austrian Grand Prix")).findFirst().orElseThrow();
        var stops=season.event("stops",race).stream().filter(s->s.get("Driver").equals("George Russell")).toList();
        assertEquals("Medium",stops.getFirst().get("Off"));
        assertEquals("Hard",stops.getFirst().get("On"));
        assertEquals("Hard",stops.getLast().get("Off"));
        assertEquals("Hard",stops.getLast().get("On"));
        assertFalse(stops.getLast().getBoolean("Simulated"));
    }
}
