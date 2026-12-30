package services;

import java.util.*;
import models.*;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class F1RecordsTest {
    final UserAccount admin=new UserAccount(2L,"admin",Role.ADMIN,null,true);
    final UserAccount manager=new UserAccount(3L,"manager",Role.TEAM_MANAGER,1L,true);
    final UserAccount official=new UserAccount(1L,"official",Role.RACE_OFFICIAL,null,true);
    History season() throws Exception{return History.stored(new History(2026).json(),1);}

    @Test void managerPermissionsFollowAccountAndSeason() throws Exception{
        var h=season();
        var team=h.rows("fleet").getFirst().getString("Team");
        var changes=Map.of("Engine","New engine");
        assertThrows(ServiceException.class,()->F1Records.change(h,manager,"fleet",0,changes,false));
        h.assign(manager.accountId(),team);
        var restored=History.stored(h.json(),2);
        F1Records.change(restored,manager,"fleet",0,changes,false);
        assertEquals("New engine",restored.rows("fleet").getFirst().get("Engine"));
        assertThrows(ServiceException.class,()->F1Records.change(restored,manager,"fleet",2,changes,false));
        assertThrows(ServiceException.class,()->F1Records.change(restored,official,"fleet",0,changes,false));
        assertThrows(ServiceException.class,()->F1Records.change(restored,manager,"drivers",0,Map.of("Nationality","Italy"),false));
        assertNull(new History(2025).assignment(manager.accountId()));
    }

    @Test void draftResultsCountOnceAtApproval() throws Exception{
        var h=season();
        var first=h.rows("standings").getFirst();
        double before=((Number)first.get("Points")).doubleValue();
        F1Records.change(h,official,"races",-1,Map.of("Round","40","Race","Test GP","Circuit","Albert Park Circuit",
            "Date","2026-12-30","Laps","50","Km","260","Weather","Dry"),false);
        var race=h.rows("races").getLast();
        var entry=Map.of("race",race.get("id").toString(),"Driver",first.getString("Driver"),"Team",first.getString("Team"),
            "Number","1","Grid","1","Result","1","Laps","50","Points","25","Time","1:20:00","Penalty","");
        F1Records.change(h,official,"entries",-1,entry,false);
        assertThrows(ServiceException.class,()->F1Records.change(h,official,"entries",-1,entry,false));
        assertEquals(before,((Number)first.get("Points")).doubleValue());
        F1Records.approve(h,race.getInteger("id"),official);
        assertEquals(before+25,((Number)first.get("Points")).doubleValue());
        assertThrows(ServiceException.class,()->F1Records.approve(h,race.getInteger("id"),official));
        assertThrows(ServiceException.class,()->F1Records.change(h,admin,"entries",h.rows("entries").size()-1,Map.of(),true));
    }

    @Test void linkedRecordsAndPitTotals() throws Exception{
        var h=season();
        assertThrows(ServiceException.class,()->F1Records.change(h,admin,"teams",0,Map.of(),true));
        assertThrows(ServiceException.class,()->F1Records.change(h,admin,"fleet",0,Map.of(),true));
        var values=Map.of("Driver","Test Driver","Numbers","98","Nationality","Germany");
        F1Records.change(h,admin,"drivers",-1,values,false);
        int last=h.rows("drivers").size()-1;
        F1Records.change(h,admin,"drivers",last,Map.of("Numbers","99"),false);
        assertEquals("99",h.rows("drivers").getLast().get("Numbers"));
        F1Records.change(h,admin,"drivers",last,Map.of(),true);
        F1Records.change(h,official,"stops",0,Map.of(),true);
        assertEquals(h.rows("stops").size(),h.rows("pits").stream().mapToInt(p->p.getInteger("Stops")).sum());
    }
}
