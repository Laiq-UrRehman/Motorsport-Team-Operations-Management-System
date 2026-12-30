import org.bson.Document;
import java.io.UncheckedIOException;
import java.util.*;
import models.*;
import services.*;
import static models.Role.*;

public final class ConsoleMain {
    private final Terminal ui;
    private ChampionshipSession session;

    ConsoleMain(Terminal ui) { this.ui = ui; }

    public static void main(String[] args) {
        new ConsoleMain(new Terminal()).run();
    }

    void run() {
        ui.print("MOTORSPORT  /  Championship & Team Operations");
        ui.print("Enter a menu number. Type :back at a form prompt to cancel.");
        try {
            ui.menu("Start", "Exit",
                    Terminal.option("Sign in to the live database", this::login),
                    Terminal.option("Set up the first administrator", this::firstAdmin),
                    Terminal.option("Check database settings", this::settings));
        } catch (NoSuchElementException end) {
            ui.print("Input closed.");
        } catch (UncheckedIOException error) {
            ui.print("Unable to read from the terminal.");
        } catch (ServiceException failure) {
            ui.print(failure.getMessage());
        }
    }

    private void settings() {
        for (String key : List.of("ORACLE_JDBC_URL", "ORACLE_USER", "ORACLE_PASSWORD", "MONGODB_URI", "MONGODB_DATABASE")) {
            String value = System.getenv(key);
            String fallback = key.equals("MONGODB_DATABASE") ? "default motorsport" : "missing";
            ui.print(key + "  " + (value == null || value.isBlank() ? fallback : "set"));
        }
        ui.print("Oracle is required for live mode. Example URL: jdbc:oracle:thin:@//localhost:1521/FREEPDB1");
        ui.print("New Oracle schema: run database/oracle/install.sql as its owner.");
        ui.print("Existing league: run database/oracle/11_f1.sql once.");
        ui.print("Refresh MongoDB as administrator for pit reports.");
        ui.print("Sign in and use the dashboard to test the actual connections.");
    }

    private void firstAdmin() throws ServiceException {
        try (var backend = new MotorsportBackend()) {
            if (!ui.confirm("Initialize league.admin in the configured Oracle database?")) return;
            backend.initializeAdmin(ui.newPassword());
            ui.print("Administrator ready. Sign in as league.admin.");
        }
    }

    private void login() throws ServiceException {
        try (var backend = new MotorsportBackend();
             var signedIn = backend.login(ui.text("Username"), ui.password("Password"))) {
            session = signedIn;
            UserAccount user = session.currentUser();
            if(!session.formulaOne().ready())throw new IllegalArgumentException("Run 11_f1.sql and initialize the F1 seasons first.");
            ui.print("Signed in as "+user.username());
            ui.menu("F1 championship","Sign out",
                    Terminal.option("Browse a season",this::browse),
                    user.roleCode()==ADMIN?Terminal.option("Refresh MongoDB",()->session.formulaOne().refreshAll()):null);
        } catch (ServiceException failure) {
            if (failure.code() != ErrorCode.AUTHENTICATION) throw failure;
            ui.print(failure.getMessage());
        } finally {
            session = null;
        }
    }

    private void browse() throws ServiceException {
        String answer=ui.line("Year 2012–2026 (Enter for 2026)");
        int year=answer.isBlank()?History.LAST:Integer.parseInt(answer);
        if(year<History.FIRST||year>History.LAST) throw new IllegalArgumentException("Choose a year from 2012 to 2026.");
        History archive=session.formulaOne().load(year);
        ui.print(archive.credit());
        ui.print("%d races  |  %d teams  |  %d season drivers".formatted(
                archive.rows("races").size(),archive.rows("teams").size(),archive.rows("drivers").size()));
        ui.menu("F1 database   /   "+year,"Back",
                Terminal.option("Driver standings",()->rows(archive.rows("standings"))),
                Terminal.option("Calendar and results",()->race(archive)),
                Terminal.option("Teams and chassis",()->rows(archive.rows("cars"))),
                Terminal.option("Constructor standings",()->rows(archive.rows("constructors"))),
                Terminal.option("Drivers",()->rows(archive.rows("drivers"))),
                Terminal.option("Circuits",()->rows(archive.rows("circuits"))),
                Terminal.option("Pit performance (ms)",()->rows(archive.rows("pits"))),
                Terminal.option("Personnel and garage",()->workshop(archive)));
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
