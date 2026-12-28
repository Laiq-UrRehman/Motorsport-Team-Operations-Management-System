import java.util.*;
import models.ServiceException;
import models.*;
import services.*;
import static models.Role.*;
import static models.ResultStatus.*;

final class RaceConsole {
    private final Terminal ui;
    private final ChampionshipSession session;
    private final RaceService races;
    private final Season season;
    private final Role role;
    private boolean deleted;

    RaceConsole(Terminal ui, ChampionshipSession session, Season season) {
        this.ui = ui;
        this.session = session;
        this.races = session.races();
        this.season = season;
        this.role = session.currentUser().roleCode();
    }

    void open(RaceSheet sheet) throws ServiceException {
        int displayed = -1;
        while (!deleted) {
            Race race = sheet.race();
            if (race.revision() != displayed) {
                show(sheet);
                displayed = race.revision();
            }
            boolean draft = race.approvedAt() == null;
            boolean editor = draft && role != TEAM_MANAGER;
            boolean official = draft && role == RACE_OFFICIAL;
            if (!ui.choose(race.raceName(), "Back",
                    Terminal.option("Reload race and entries", () -> show(races.loadRace(race.raceId()))),
                    Terminal.option("Show a driver's stops and penalties", () -> incidents(race)),
                    draft ? Terminal.option("Add or edit pit stop", () -> stop(race)) : null,
                    draft ? Terminal.option("Delete pit stop", () -> deleteStop(race)) : null,
                    editor ? Terminal.option("Edit draft and results", () -> edit(sheetFor(race))) : null,
                    editor ? Terminal.option("Delete draft", () -> deleteRace(race)) : null,
                    official ? Terminal.option("Add or edit penalty", () -> penalty(race)) : null,
                    official ? Terminal.option("Withdraw penalty", () -> withdraw(race)) : null,
                    official ? Terminal.option("Approve final results", () -> approve(race)) : null)) return;
            if (!deleted) sheet = races.loadRace(race.raceId());
        }
    }

    private RaceSheet sheetFor(Race race) throws ServiceException {
        var current = races.loadRace(race.raceId());
        if (current.race().revision() != race.revision()) {
            throw new IllegalArgumentException("The race has changed. Review the new grid first.");
        }
        return current;
    }

    private void show(RaceSheet sheet) {
        Race r = sheet.race();
        ui.print("\n" + r.raceName() + "  |  " + (r.raceId() == null ? "New draft" : "Race ID " + r.raceId())
                + "  |  Circuit " + r.circuitId() + "  |  Round " + r.roundNo());
        ui.print(r.startsAt() + "  |  " + r.scheduledLaps() + " laps  |  Revision " + r.revision()
                + (r.approvedAt() == null ? "  |  Draft" : "  |  Approved by " + r.approvedBy() + " at " + r.approvedAt()));
        ui.print("Grid  Driver ID  Car ID  Status       Place  Laps  Elapsed (ms)");
        for (var e : sheet.entries()) {
            ui.print("%4d  %9d  %6d  %-11s  %5s  %4d  %12s".formatted(e.gridPosition(), e.driverId(),
                    e.carId(), e.resultStatus(), Objects.toString(e.finishPosition(), "-"), e.lapsCompleted(),
                    Objects.toString(e.elapsedMs(), "-")));
        }
    }

    private void incidents(Race r) throws ServiceException {
        long driver = ui.id("Driver ID");
        var visits = races.listPitStops(r.raceId(), driver);
        var rulings = races.listPenalties(r.raceId(), driver);
        ui.print(visits.size() + " stops, " + rulings.size() + " penalties");
        visits.forEach(s -> ui.print(s.toString()));
        rulings.forEach(p -> ui.print(p.toString()));
    }

    private void stop(Race r) throws ServiceException {
        var stop = new PitStop(r.raceId(), ui.id("Driver ID"), ui.number("Stop number (existing to edit)"),
                ui.number("Lap"), ui.time("Stopped at", false), ui.number("Duration in milliseconds"));
        if (ui.confirm("Save " + stop + "?")) {
            races.savePitStop(stop, r.revision());
            ui.print("Stop saved.");
        }
    }

    private void deleteStop(Race r) throws ServiceException {
        long driver = ui.id("Driver ID");
        int number = ui.number("Stop number");
        if (ui.confirm("Delete stop " + number + " for driver " + driver + "?")) {
            races.deletePitStop(r.raceId(), driver, number, r.revision());
            ui.print("Stop removed.");
        }
    }

    private void penalty(Race r) throws ServiceException {
        var sanction = new Penalty(ui.optionalId("Penalty ID (Enter for new)"), r.raceId(),
                ui.id("Driver ID"), ui.time("Issued at", false), ui.text("Reason"), ui.number("Seconds added"));
        if (ui.confirm("Save " + sanction + "?")) {
            ui.print("Saved " + races.savePenalty(sanction, r.revision()));
        }
    }

    private void withdraw(Race r) throws ServiceException {
        var rulings = races.listPenalties(r.raceId(), ui.id("Driver ID"));
        if (rulings.isEmpty()) {
            ui.print("No penalties for this driver.");
            return;
        }
        rulings.forEach(p -> ui.print(p.toString()));
        long id = ui.id("Penalty ID");
        if (rulings.stream().noneMatch(p -> p.penaltyId() == id)) {
            throw new IllegalArgumentException("Select a penalty from this race and driver.");
        }
        if (ui.confirm("Withdraw penalty " + id + "?")) {
            races.deletePenalty(id, r.revision());
            ui.print("Penalty withdrawn.");
        }
    }

    private void approve(Race r) throws ServiceException {
        show(sheetFor(r));
        if (ui.confirm("Have you applied all penalties to the classification? Approval locks this race permanently.")) {
            races.approveResults(r.raceId(), r.revision());
            ui.print("Results approved.");
        }
    }

    private void deleteRace(Race r) throws ServiceException {
        if (ui.confirm("Delete draft " + r.raceName() + " and its entries?")) {
            races.deleteRace(r.raceId(), r.revision());
            deleted = true;
            ui.print("Draft deleted.");
        }
    }

    private Race header(Race old) {
        return new Race(old == null ? null : old.raceId(), season.seasonId(), ui.id("Circuit ID"),
                ui.number("Round number"), ui.text("Race name"), ui.time("Start in " + season.seasonYear(), false),
                ui.number("Scheduled laps"), old == null ? 1 : old.revision(), null, null);
    }

    private RaceParticipation entry(Long raceId) {
        long driver = ui.id("Driver ID (existing to edit)");
        long car = ui.id("Car ID");
        int grid = ui.number("Grid position");
        ResultStatus status = ResultStatus.valueOf(ui.text("PENDING, CLASSIFIED, DNF or DSQ").toUpperCase(Locale.ROOT));
        Integer place = status == CLASSIFIED ? ui.number("Finishing position") : null;
        int laps = status == PENDING ? 0 : ui.number("Laps completed");
        Long elapsed = status == PENDING ? null : ui.optionalId("Elapsed milliseconds (Enter for none)");
        return new RaceParticipation(raceId, driver, car, grid, status, place, laps, elapsed);
    }

    void edit(RaceSheet existing) throws ServiceException {
        Draft draft = new Draft();
        if (existing == null) {
            draft.race = header(null);
        } else {
            draft.race = existing.race();
            for (var row : existing.entries()) draft.entries.put(row.driverId(), row);
        }
        while (!draft.saved && ui.choose("Unsaved draft: " + draft.race.raceName(), "Discard changes",
                Terminal.option("Preview grid", () -> show(draft.sheet())),
                Terminal.option("Add or replace a driver result", () -> {
                    var result = entry(draft.race.raceId());
                    draft.entries.put(result.driverId(), result);
                    ui.print("Staged driver " + result.driverId() + ". Use Save to commit.");
                }),
                Terminal.option("Remove driver from draft", () -> {
                    long id = ui.id("Driver ID");
                    if (draft.entries.remove(id) == null) ui.print("Driver not on the grid.");
                    else ui.print("Removed from preview. Use Save to commit.");
                }),
                Terminal.option("Change race details", () -> draft.race = header(draft.race)),
                Terminal.option("Show active drivers and cars", this::eligible),
                Terminal.option("Save full draft", () -> {
                    RaceSheet proposed = draft.sheet();
                    show(proposed);
                    if (ui.confirm("Save the race and all " + proposed.entries().size() + " entries together?")) {
                        Race result = races.saveRace(proposed).race();
                        draft.saved = true;
                        ui.print("Saved race ID " + result.raceId() + ", revision " + result.revision() + ".");
                    }
                }))) {
        }
    }

    private void eligible() throws ServiceException {
        var cars = session.garage().findCars("");
        for (var seat : session.roster().listRegistrations(season.seasonId())) {
            if (seat.activeSeat() == null) continue;
            var ids = cars.stream().filter(c -> c.teamId().equals(seat.teamId())).map(Car::carId).toList();
            ui.print("Driver " + seat.driverId() + "  |  Team " + seat.teamId() + "  |  Cars " + ids);
        }
    }

    private static final class Draft {
        Race race;
        boolean saved;
        final Map<Long, RaceParticipation> entries = new LinkedHashMap<>();

        RaceSheet sheet() {
            return new RaceSheet(race, entries.values().stream()
                    .sorted(Comparator.comparingInt(RaceParticipation::gridPosition)).toList());
        }
    }
}
