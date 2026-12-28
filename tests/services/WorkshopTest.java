package services;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static java.util.stream.Collectors.toMap;

class WorkshopTest {
    @Test void workshopRecordsAgreeAcrossSeasons() throws Exception {
        for(int year=History.FIRST;year<=History.LAST;year++) {
            var h=new History(year);
            var crew=h.rows("crew").stream().collect(toMap(p->p.get("Name"),p->p));
            var cars=h.rows("fleet").stream().collect(toMap(c->c.get("Car"),c->c));
            var fits=h.rows("installations").stream().collect(toMap(f->f.get("Serial"),f->f));
            assertEquals(h.rows("cars").size()*2,cars.size());
            for(var car:cars.values()) {
                assertFalse(car.getString("Engine").isBlank());
                for(String role:new String[]{"Engineer","Mechanic"})
                    assertEquals(car.get("Team"),crew.get(car.get(role)).get("Team"));
                var parts=h.rows("components").stream().filter(p->car.get("Car").equals(p.get("Car"))).toList();
                assertEquals(8,parts.size());
                assertEquals(6,parts.stream().filter(p->"Fitted".equals(p.get("Status")))
                        .map(p->p.get("Component")).distinct().count());
            }
            assertFalse(h.rows("maintenance").isEmpty());
            for(var job:h.rows("maintenance")) {
                var fit=fits.get(job.get("Serial"));
                var car=cars.get(job.get("Car"));
                assertEquals(car.get("Car"),fit.get("Car"));
                assertEquals(car.get("Team"),job.get("Team"));
                assertEquals(car.get("Mechanic"),job.get("Mechanic"));
                String date=job.getString("Date");
                assertTrue(date.compareTo(fit.getString("Installed"))>=0);
                assertTrue(fit.get("Removed")==null || date.compareTo(fit.getString("Removed"))<0);
            }
        }
    }
}
