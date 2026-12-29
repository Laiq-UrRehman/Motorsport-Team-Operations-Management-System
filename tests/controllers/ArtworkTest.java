package controllers;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import services.History;
import static org.junit.jupiter.api.Assertions.*;

class ArtworkTest {
    @Test void transfersUseTheTeamWithMostStarts() throws Exception {
        assertEquals("Racing Bulls",new History(2026).mainTeam("Liam Lawson"));
        assertEquals("Red Bull",new History(2016).mainTeam("Max Verstappen"));
        assertEquals("Williams",new History(2020).mainTeam("George Russell"));
    }

    @Test void everyArchivedRaceAndCountryHasArtwork() throws Exception {
        var paths=new Properties();
        try(var in=getClass().getResourceAsStream("/images/tracks.properties")) {
            paths.load(new InputStreamReader(in,StandardCharsets.UTF_8));
        }
        var credits=new Properties();
        try(var in=getClass().getResourceAsStream("/images/drivers/credits.properties")) {
            credits.load(new InputStreamReader(in,StandardCharsets.UTF_8));
        }
        var sources=new Properties();
        try(var in=getClass().getResourceAsStream("/images/seasons/sources.properties")) {
            sources.load(new InputStreamReader(in,StandardCharsets.UTF_8));
        }
        var faces=new Properties();
        try(var in=getClass().getResourceAsStream("/images/seasons/faces.properties")) {
            faces.load(new InputStreamReader(in,StandardCharsets.UTF_8));
        }
        for(int year=History.FIRST;year<=History.LAST;year++) {
            var book=new History(year);
            for(var driver:book.rows("drivers")) {
                String name=driver.getString("Driver");
                assertTrue(faces.containsKey(name),name);
                assertTrue(getClass().getResource("/images/drivers/"+name+".jpg")!=null
                        || getClass().getResource("/images/drivers/"+name+".png")!=null,name);
                assertTrue(credits.containsKey(name),name);
                assertNotNull(book.mainTeam(name),name);
            }
            for(var team:book.rows("teams")) {
                String file=sources.getProperty("badge-"+year+"-"+team.getString("Team"));
                assertNotNull(file,team.toString());
                assertNotNull(getClass().getResource("/images/seasons/"+file));
                assertTrue(sources.containsKey(file));
            }
            for(var race:book.rows("races")) {
                var circuit=race.getString("Circuit");
                assertTrue(paths.getProperty(circuit,"").matches("M.+ Z"),circuit);
            }
            for(String table:new String[]{"teams","drivers","circuits"})
                for(var row:book.rows(table)) {
                    String country=row.getString(table.equals("drivers")?"Nationality":"Country");
                    assertNotNull(getClass().getResource("/images/flags/"+country+".png"),country);
                }
        }
    }
}
