import java.io.UncheckedIOException;
import java.time.Instant;
import java.util.*;
import models.*;
import services.*;
import static models.Role.*;

public final class ConsoleMain {
    private final Terminal ui;
    private ChampionshipSession session;
    private Season season;

    ConsoleMain(Terminal ui) { this.ui = ui; }

    public static void main(String[] args) {
        new ConsoleMain(new Terminal()).run();
    }

    void run() {
        ui.print("MOTORSPORT  /  Championship & Team Operations");
        ui.print("Enter a menu number. Type :back at a form prompt to cancel.");
        try {
            ui.menu("Start", "Exit",
                    Terminal.option("Browse the offline F1 archive", () -> new Demo(ui).open()),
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
        ui.print("Existing Phase C schema: run database/oracle/10_backend.sql once.");
        ui.print("For pit reports, run python database/mongodb/setup.py schema, then refresh as admin.");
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
            season = session.catalog().listSeasons().stream().findFirst().orElse(null);
            ui.print("Signed in as " + user.username() + "  |  " + user.roleCode()
                    + (user.teamId() == null ? "" : "  |  Team " + user.teamId()));
            showSeason();
            ui.menu("Live championship", "Sign out",
                    Terminal.option("Dashboard and system checks", this::dashboard),
                    Terminal.option("Select season", this::selectSeason),
                    Terminal.option("Seasons, circuits and teams", this::catalog),
                    Terminal.option("Personnel and driver registrations", this::roster),
                    Terminal.option("Cars and garage", this::garage),
                    Terminal.option("Races, results, pit stops and penalties", this::races),
                    Terminal.option("Standings and pit reports", this::reports),
                    admin() ? Terminal.option("Manage accounts", this::accounts) : null,
                    admin() ? Terminal.option("Refresh MongoDB from Oracle", this::refresh) : null);
        } catch (ServiceException failure) {
            if (failure.code() != ErrorCode.AUTHENTICATION) throw failure;
            ui.print(failure.getMessage());
        } finally {
            session = null;
            season = null;
        }
    }

    private boolean admin() { return session.currentUser().roleCode() == ADMIN; }
    private boolean manager() { return session.currentUser().roleCode() == TEAM_MANAGER; }
    private boolean official() { return session.currentUser().roleCode() == RACE_OFFICIAL; }
    private long teamId() { return manager() ? session.currentUser().teamId() : ui.id("Team ID"); }
    private long seasonId() {
        if (season == null) throw new IllegalArgumentException("Create a season first.");
        return season.seasonId();
    }

    private void showSeason() {
        ui.print(season == null ? "No season selected." :
                "Season " + season.seasonYear() + "  |  ID " + season.seasonId());
    }

    private void selectSeason() throws ServiceException {
        List<Season> seasons = session.catalog().listSeasons();
        for (var s : seasons) ui.print("ID " + s.seasonId() + "  " + s.seasonYear());
        if (seasons.isEmpty()) {
            ui.print("No seasons yet.");
            return;
        }
        long choice = ui.id("Season ID");
        season = seasons.stream().filter(s -> s.seasonId() == choice).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Choose one of the listed IDs."));
        showSeason();
    }

    private void dashboard() throws ServiceException {
        showSeason();
        long id = seasonId();
        Dashboard d = session.reports().dashboard(id);
        ui.print("Oracle connected  |  %d races, %d approved, %d visible entries, %d cars"
                .formatted(d.scheduledRaces(), d.approvedRaces(), d.visibleEntries(), d.visibleCars()));
        ui.print("%d teams  |  %d circuits  |  %d people  |  %d registrations".formatted(
                session.catalog().findTeams("").size(), session.catalog().findCircuits("").size(),
                session.roster().findPersonnel(id, "").size(), session.roster().listRegistrations(id).size()));
        if (!official()) ui.print("Components: " + session.garage().findComponents("").size());
        if (admin()) ui.print("Accounts: " + session.accounts().listAccounts().size());
        ui.print("Ranked drivers: " + session.reports().driverStandings(id).size()
                + "  |  Ranked teams: " + session.reports().teamStandings(id).size());
        try {
            var pits = session.reports().pitPerformance(id);
            ui.print("MongoDB connected  |  " + pits.size() + " pit summaries"
                    + (pits.isEmpty() ? "" : "  |  Refreshed " + pits.getFirst().refreshedAt()));
        } catch (ServiceException failure) {
            if (failure.code() != ErrorCode.ANALYTICS_UNAVAILABLE) throw failure;
            ui.print("MongoDB report unavailable. Check settings and ask an admin to refresh the snapshot.");
        }
    }

    private void refresh() throws ServiceException {
        if (ui.confirm("Publish a new analytics snapshot for all seasons?")) {
            ui.print("MongoDB refreshed at " + session.reports().refreshAnalytics());
        }
    }

    private void reports() throws ServiceException {
        showSeason();
        long id = seasonId();
        ReportService reports = session.reports();
        ui.menu("Reports for " + season.seasonYear(), "Back",
                Terminal.option("Driver standings", () -> {
                    ui.print("Rank  Driver                  Team                     Starts  Wins  Points");
                    for (var r : reports.driverStandings(id)) {
                        ui.print("%4d  %-22s  %-23s  %6d  %4d  %6d".formatted(r.rank(), r.driverName(),
                                r.teamName(), r.starts(), r.wins(), r.points()));
                    }
                }),
                Terminal.option("Team standings", () -> {
                    ui.print("Rank  Team                     Starts  Wins  Points");
                    for (var r : reports.teamStandings(id)) {
                        ui.print("%4d  %-23s  %6d  %4d  %6d".formatted(r.rank(), r.teamName(), r.starts(), r.wins(), r.points()));
                    }
                }),
                Terminal.option("MongoDB pit performance", () -> {
                    var rows = reports.pitPerformance(id);
                    if (rows.isEmpty()) ui.print("No approved stops in this snapshot for your season and team scope.");
                    else ui.print("Refreshed " + rows.getFirst().refreshedAt());
                    for (var r : rows) {
                        ui.print("%-23s  %d stops  |  mean %s ms  |  fastest %d ms".formatted(
                                r.teamName(), r.stopCount(), r.averageMs(), r.fastestMs()));
                    }
                }));
    }

    private void list(List<?> rows) {
        if (rows.isEmpty()) ui.print("No matching records.");
        for (var item : rows) ui.print(item.toString());
    }

    private String search() { return ui.line("Search (Enter for all)"); }
    private Long editId(String entity) { return ui.optionalId(entity + " ID (Enter to create, existing ID to replace fields)"); }
    private void saved(Object result) { ui.print("Saved " + result); }

    @FunctionalInterface private interface Delete { void run(long id) throws ServiceException; }
    private void remove(String type, Delete deletion) throws ServiceException {
        long id = ui.id(type + " ID");
        if (ui.confirm("Delete " + type + " " + id + "?")) {
            deletion.run(id);
            ui.print("Deleted.");
        }
    }

    private void catalog() throws ServiceException {
        CatalogService catalog = session.catalog();
        ui.menu("Catalog", "Back",
                Terminal.option("List seasons", () -> list(catalog.listSeasons())),
                Terminal.option("Find circuits", () -> list(catalog.findCircuits(search()))),
                Terminal.option("Find teams", () -> list(catalog.findTeams(search()))),
                admin() ? Terminal.option("Create or edit season", () -> {
                    season = catalog.saveSeason(new Season(editId("Season"), ui.number("Year")));
                    saved(season);
                }) : null,
                admin() ? Terminal.option("Create or edit circuit", () -> saved(catalog.saveCircuit(new Circuit(
                        editId("Circuit"), ui.text("Code"), ui.text("Name"), ui.text("City"), ui.text("Country"),
                        ui.number("Length in metres"))))) : null,
                admin() ? Terminal.option("Create or edit team", () -> saved(catalog.saveTeam(
                        new Team(editId("Team"), ui.text("Code"), ui.text("Name"), ui.text("Country"))))) : null,
                admin() ? Terminal.option("Delete season", () -> remove("Season", id -> {
                    catalog.deleteSeason(id);
                    if (season != null && season.seasonId() == id) {
                        season = catalog.listSeasons().stream().findFirst().orElse(null);
                        showSeason();
                    }
                })) : null,
                admin() ? Terminal.option("Delete circuit", () -> remove("Circuit", catalog::deleteCircuit)) : null,
                admin() ? Terminal.option("Delete team", () -> remove("Team", catalog::deleteTeam)) : null);
    }

    private void roster() throws ServiceException {
        RosterService roster = session.roster();
        long id = seasonId();
        ui.menu("Roster for " + season.seasonYear(), "Back",
                Terminal.option("Find personnel", () -> list(roster.findPersonnel(id, search()))),
                Terminal.option("List driver registrations", () -> list(roster.listRegistrations(id))),
                !official() ? Terminal.option("Create or edit a person", this::person) : null,
                !official() ? Terminal.option("Delete a person", () -> remove("Personnel", roster::deletePersonnel)) : null,
                admin() ? Terminal.option("Register driver or change seat", () -> {
                    long driver = ui.id("Driver ID");
                    long team = teamId();
                    String seat = ui.line("Seat 1 or 2 (Enter for inactive)");
                    saved(roster.saveRegistration(new DriverRegistration(id, driver, team,
                            seat.isEmpty() ? null : Integer.valueOf(seat))));
                }) : null,
                admin() ? Terminal.option("Remove a registration", () -> remove("Driver",
                        driver -> roster.deleteRegistration(id, driver))) : null);
    }

    private void person() throws ServiceException {
        String kind = ui.text(admin() ? "Driver, engineer or mechanic" : "Engineer or mechanic").toLowerCase(Locale.ROOT);
        if (!(kind.equals("engineer") || kind.equals("mechanic") || admin() && kind.equals("driver"))) {
            throw new IllegalArgumentException("Choose a listed personnel type.");
        }
        Long id = editId("Personnel");
        String first = ui.text("First name");
        String last = ui.text("Last name");
        String email = ui.text("Email");
        String numbers = ui.line("Phone numbers with +country code, comma separated (Enter for none)");
        List<String> phones = numbers.isEmpty() ? List.of() : Arrays.stream(numbers.split(",")).map(String::strip).toList();
        Personnel person = switch (kind) {
            case "driver" -> new Driver(id, first, last, email, phones, ui.text("Licence number"), ui.number("Racing number"));
            case "engineer" -> new Engineer(id, first, last, email, phones, teamId(), ui.text("Specialty"),
                    ui.optionalId("Supervisor ID (Enter for none)"));
            default -> new Mechanic(id, first, last, email, phones, teamId(), ui.text("Qualification"));
        };
        saved(session.roster().savePersonnel(person));
    }

    private void garage() throws ServiceException {
        GarageService garage = session.garage();
        if (official()) {
            list(garage.findCars(search()));
            return;
        }
        ui.menu("Garage", "Back",
                Terminal.option("Find cars", () -> list(garage.findCars(search()))),
                Terminal.option("Find components", () -> list(garage.findComponents(search()))),
                Terminal.option("List installations", () -> list(garage.listInstallations(ui.id("Car ID")))),
                Terminal.option("List maintenance", () -> list(garage.listMaintenance(ui.id("Car ID")))),
                Terminal.option("Create or edit car", () -> saved(garage.saveCar(
                        new Car(editId("Car"), teamId(), ui.text("Chassis number"), ui.text("Model"))))),
                Terminal.option("Create or edit component", () -> saved(garage.saveComponent(
                        new Component(editId("Component"), teamId(), ui.text("Serial number"), ui.text("Part type"))))),
                Terminal.option("Install, edit or remove a fitted part", () -> saved(garage.saveInstallation(
                        new ComponentInstallation(editId("Installation"), ui.id("Component ID"), ui.id("Car ID"),
                                ui.time("Installed", false), ui.time("Removed", true))))),
                Terminal.option("Create or edit maintenance job", () -> saved(garage.saveMaintenance(
                        new MaintenanceRecord(editId("Maintenance"), ui.id("Car ID"), ui.id("Mechanic ID"),
                                ui.time("Performed", false), ui.text("Work summary"))))),
                Terminal.option("Delete car", () -> remove("Car", garage::deleteCar)),
                Terminal.option("Delete component", () -> remove("Component", garage::deleteComponent)),
                Terminal.option("Delete installation record", () -> remove("Installation", garage::deleteInstallation)),
                Terminal.option("Delete maintenance record", () -> remove("Maintenance", garage::deleteMaintenance)));
    }

    private void accounts() throws ServiceException {
        AccountService accounts = session.accounts();
        ui.menu("Accounts", "Back",
                Terminal.option("List accounts", () -> list(accounts.listAccounts())),
                Terminal.option("Create account", () -> {
                    String name = ui.text("Username");
                    Role role = Role.valueOf(ui.text("Role (ADMIN, TEAM_MANAGER or RACE_OFFICIAL)").toUpperCase(Locale.ROOT));
                    Long team = role == TEAM_MANAGER ? ui.id("Team ID") : null;
                    var account = new UserAccount(null, name, role, team, true);
                    saved(accounts.createAccount(account, ui.newPassword()));
                }),
                Terminal.option("Reset password", () -> {
                    long id = ui.id("Account ID");
                    if (!ui.confirm("Reset password for account " + id + " and revoke its sessions?")) return;
                    accounts.resetPassword(id, ui.newPassword());
                    ui.print("Password reset.");
                }),
                Terminal.option("Enable or disable account", () -> {
                    long id = ui.id("Account ID");
                    UserAccount user = accounts.listAccounts().stream().filter(u -> u.accountId() == id)
                            .findFirst().orElseThrow(() -> new IllegalArgumentException("Account unavailable."));
                    if (ui.confirm((user.enabled() ? "Disable " : "Enable ") + user.username() + "?")) {
                        saved(accounts.setEnabled(id, !user.enabled()));
                    }
                }));
    }

    private void races() throws ServiceException {
        long id = seasonId();
        RaceService races = session.races();
        displayCalendar(races.findRaces(id, ""));
        ui.menu("Races for " + season.seasonYear(), "Back",
                Terminal.option("Search calendar", () -> displayCalendar(races.findRaces(id, search()))),
                Terminal.option("Open a race", () -> {
                    long key = ui.id("Race ID");
                    RaceSheet sheet = races.loadRace(key);
                    if (sheet.race().seasonId() != id) throw new IllegalArgumentException("Select the correct season first.");
                    new RaceConsole(ui, session, season).open(sheet);
                }),
                !manager() ? Terminal.option("Create draft race", () -> new RaceConsole(ui, session, season).edit(null)) : null);
    }

    private void displayCalendar(List<Race> races) {
        if (races.isEmpty()) ui.print("No matching races.");
        for (var r : races) {
            ui.print("ID %-6d  Round %2d  %-25s  %s  %s".formatted(r.raceId(), r.roundNo(), r.raceName(),
                    r.startsAt(), r.approvedAt() == null ? "Draft" : "Approved"));
        }
    }
}
