package controllers;

import org.junit.jupiter.api.Test;
import services.History;
import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import java.util.stream.Collectors;

class SeasonDataTest {
    @Test void checkEverySeasonAndGrid() throws Exception {
        int races=0,entries=0;
        Set<String> drivers=new HashSet<>(),constructors=new HashSet<>();
        for(int year=History.FIRST;year<=History.LAST;year++) {
            History book=new History(year);
            var teams=book.rows("teams");
            teams.forEach(t->constructors.add(t.getString("Team")));
            var names=book.rows("drivers").stream().map(r->r.getString("Driver")).collect(Collectors.toSet());
            drivers.addAll(names);
            assertEquals(names.size(),book.rows("drivers").size());
            assertTrue(teams.stream().allMatch(r->r.getInteger("Cars")==2));
            for(var race:book.rows("races")) {
                var grid=book.event("entries",race);
                entries+=grid.size();
                races++;
                assertEquals(1,grid.stream().filter(e->Integer.valueOf(1).equals(e.get("Result"))).count());
                assertEquals(grid.size(),grid.stream().map(r->r.get("Driver")).distinct().count());
                assertTrue(grid.stream().allMatch(r->names.contains(r.getString("Driver"))));
                var counts=grid.stream().collect(Collectors.groupingBy(r->r.getString("Team"),Collectors.counting()));
                assertTrue(counts.values().stream().allMatch(n->n<=2));
                assertTrue(Double.parseDouble(race.getString("Km"))>0);
            }
        }
        assertEquals(314,races);
        assertEquals(6512,entries);
        assertEquals(76,drivers.size());
        assertTrue(constructors.size()>=15);
    }

    @Test void substitutionsRaceDistancesAndChampionshipScores() throws Exception {
        var book=new History(2025);
        assertEquals(10,book.rows("teams").size());
        assertEquals(21,book.rows("drivers").size());
        assertEquals(20,book.event("entries",book.rows("races").getFirst()).size());
        assertEquals("Lando Norris",book.rows("standings").getFirst().get("Driver"));
        var singapore=book.rows("races").get(17);
        assertEquals("Marina Bay Street Circuit",singapore.get("Circuit"));
        assertEquals("305.337",singapore.get("Km"));
        assertEquals("George Russell",book.event("entries",singapore).getFirst().get("Driver"));
        var teams=book.rows("entries").stream().filter(r->"Yuki Tsunoda".equals(r.get("Driver")))
                .map(r->r.get("Team")).collect(Collectors.toSet());
        assertEquals(Set.of("Red Bull","Racing Bulls"),teams);
        assertEquals(395.5,new History(2021).rows("standings").getFirst().getDouble("Points"));
    }
}
