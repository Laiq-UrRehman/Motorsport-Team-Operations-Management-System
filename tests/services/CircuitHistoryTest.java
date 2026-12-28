package services;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CircuitHistoryTest {
    @Test void doubleHeaderKeepsBothEventsAndTheirOwnResults() throws Exception {
        var races=History.circuitHistory("Silverstone Circuit");
        var events=races.stream().filter(r->r.getInteger("Year")==2020).toList();
        assertEquals(2,events.size());
        assertEquals("70th Anniversary Grand Prix",events.getFirst().get("Race"));
        assertEquals("Max Verstappen",events.getFirst().get("Driver"));
        assertEquals("Lewis Hamilton",events.getLast().get("Driver"));
        var season=new History(2020);
        for(var event:events) {
            var entries=season.event("entries",event);
            assertFalse(entries.isEmpty());
            assertTrue(entries.stream().allMatch(e->e.get("Race").equals(event.get("Race"))));
            assertFalse(season.event("stops",event).isEmpty());
        }
    }
}
