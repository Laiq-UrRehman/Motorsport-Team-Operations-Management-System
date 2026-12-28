import services.History;
import java.io.IOException;
import java.util.*;
import org.bson.Document;
import models.ServiceException;

final class Demo {
    private final Terminal ui;
    Demo(Terminal ui) { this.ui = ui; }

    void open() throws ServiceException {
        String answer=ui.line("Year 2012–2026 (Enter for 2026)");
        int year=answer.isBlank()?History.LAST:Integer.parseInt(answer);
        if(year<History.FIRST||year>History.LAST) throw new IllegalArgumentException("Choose a year from 2012 to 2026.");
        try {
            History archive=new History(year);
            ui.print(archive.credit());
            ui.print("%d races  |  %d teams  |  %d season drivers".formatted(
                    archive.rows("races").size(),archive.rows("teams").size(),archive.rows("drivers").size()));
            ui.menu("F1 archive   /   "+year,"Back",
                    Terminal.option("Driver standings",()->rows(archive.rows("standings"))),
                    Terminal.option("Calendar and results",()->race(archive)),
                    Terminal.option("Teams and chassis",()->rows(archive.rows("cars"))),
                    Terminal.option("Constructor standings",()->rows(archive.rows("constructors"))),
                    Terminal.option("Drivers",()->rows(archive.rows("drivers"))),
                    Terminal.option("Circuits",()->rows(archive.rows("circuits"))),
                    Terminal.option("Pit performance (ms)",()->rows(archive.rows("pits"))),
                    Terminal.option("Personnel and garage",()->workshop(archive)));
        } catch(IOException error) {ui.print("Archive unavailable for "+year);}
    }

    private void workshop(History archive) throws ServiceException {
        var teams=archive.rows("teams");
        for(int i=0;i<teams.size();i++)ui.print((i+1)+"  "+teams.get(i).getString("Team"));
        int index=ui.number("Team number")-1;
        if(index<0||index>=teams.size())throw new IllegalArgumentException("Choose a listed team.");
        String team=teams.get(index).getString("Team");
        java.util.function.Consumer<String> show=table->rows(archive.rows(table).stream()
                .filter(r->team.equals(r.getString("Team"))).toList());
        ui.menu(team,"Back",
                Terminal.option("Personnel",()->show.accept("crew")),
                Terminal.option("Cars",()->show.accept("fleet")),
                Terminal.option("Components",()->show.accept("components")),
                Terminal.option("Installations",()->show.accept("installations")),
                Terminal.option("Maintenance",()->show.accept("maintenance")));
    }

    private void race(History archive) {
        var events=archive.rows("races");
        rows(events);
        int round=ui.number("Round");
        var event=events.stream().filter(r->r.getInteger("Round")==round).findFirst()
                .orElseThrow(()->new IllegalArgumentException("Unknown round."));
        ui.print(event.getString("Race")+"   "+archive.distance(event));
        rows(archive.event("entries",event));
        if(ui.confirm("Show pit stops?"))rows(archive.event("stops",event));
    }

    private void rows(List<Document> records) {
        for(var row:records) {
            StringJoiner text=new StringJoiner("  ");
            row.forEach((key,value)->{
                if(!key.equals("race")&&!key.equals("id")&&value!=null)text.add(key+"="+value);
            });
            ui.print(text.toString());
        }
    }
}
