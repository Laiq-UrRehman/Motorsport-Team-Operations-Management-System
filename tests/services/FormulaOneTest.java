package services;

import models.ServiceException;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FormulaOneTest {
    static void apply(History book,String table,int index,Map<String,String> fields) throws ServiceException {
        F1Records.change(book,new models.UserAccount(1L,"admin",models.Role.ADMIN,null,true),table,index,fields,false);
    }


    @Test void allSeasonsRoundTrip() throws Exception {
        int races=0,entries=0,stops=0;
        for(int year=History.FIRST;year<=History.LAST;year++){
            var original=new History(year);
            var loaded=History.stored(original.json(),1);
            assertEquals(year,loaded.year);
            for(var key:java.util.List.of("teams","drivers","entries","races","stops","fleet","crew","components","maintenance"))
                assertEquals(original.rows(key),loaded.rows(key),key+" "+year);
            races+=loaded.rows("races").size();
            entries+=loaded.rows("entries").size();
            stops+=loaded.rows("stops").size();
        }
        assertEquals(314,races);
        assertEquals(6512,entries);
        assertEquals(11832,stops);
    }

    @Test void editsPersistWithoutChangingArchive() throws Exception {
        var source=new History(2026);
        var h=History.stored(source.json(),1);
        apply(h,"races",0,Map.of("Race","Test race","Weather","Rain"));
        apply(h,"stops",0,Map.of("Milliseconds","1111","On","Wet"));
        var saved=History.stored(h.json(),2);
        assertEquals("Rain",saved.rows("races").getFirst().getString("Weather"));
        assertTrue(saved.event("entries",saved.rows("races").getFirst()).stream().allMatch(e->"Test race".equals(e.get("Race"))));
        var stop=saved.rows("stops").getFirst();
        assertEquals("Wet",stop.getString("On"));
        var team=saved.rows("pits").stream().filter(t->t.get("Team").equals(stop.get("Team"))).findFirst().orElseThrow();
        assertEquals(1111,team.getInteger("Fastest"));
        assertNotEquals("Test race",source.rows("races").getFirst().get("Race"));
        assertThrows(ServiceException.class,()->apply(h,"stops",0,Map.of("Milliseconds","-1")));
        assertThrows(ServiceException.class,()->apply(h,"races",0,Map.of("Date","2024-01-01")));
        assertThrows(ServiceException.class,()->apply(h,"entries",0,Map.of("Team","Unknown")));
    }
}
