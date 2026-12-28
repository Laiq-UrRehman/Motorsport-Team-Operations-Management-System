package services;

import java.time.*;
import java.util.*;
import database.*;
import models.*;
import static models.Role.*;
import static services.Checks.*;

final class Races implements RaceService {
    private final Session session;
    Races(Session session) { this.session = session; }

    @Override public List<Race> findRaces(long seasonId, String query) throws ServiceException {
        return session.read(db -> new RaceDao(db, session.team()).search(id(seasonId), search(query)));
    }

    @Override public RaceSheet loadRace(long raceId) throws ServiceException {
        return session.read(db -> new RaceDao(db, session.team()).load(id(raceId)));
    }

    private static void unique(Set<?> values, int expectedSize) throws ServiceException {
        if (values.size() != expectedSize) {
            throw new ServiceException(ErrorCode.DUPLICATE, "Repeated driver, car, grid or classified position.");
        }
    }

    static void validate(RaceSheet sheet) throws ServiceException {
        Race r = required(required(sheet).race());
        if (r.raceId() != null) id(r.raceId());
        id(r.seasonId());
        id(r.circuitId());
        time(r.startsAt());
        text(r.raceName(), 120);
        require(r.roundNo() > 0 && r.roundNo() <= 999 && r.scheduledLaps() > 0 && r.scheduledLaps() <= 999,
                "Round and lap counts must be between 1 and 999.");
        require(r.revision() > 0 && (r.raceId() != null || r.revision() == 1), "Invalid draft revision.");
        require(r.approvedAt() == null && r.approvedBy() == null, "Save only unapproved drafts.");
        Set<Long> drivers = new HashSet<>();
        Set<Long> cars = new HashSet<>();
        Set<Integer> grid = new HashSet<>();
        Set<Integer> places = new HashSet<>();
        int classified = 0;
        for (RaceParticipation p : sheet.entries()) {
            require(Objects.equals(r.raceId(), p.raceId()), "Entry belongs to a different race.");
            drivers.add(id(p.driverId()));
            cars.add(id(p.carId()));
            grid.add(p.gridPosition());
            require(p.gridPosition() > 0 && p.gridPosition() <= 999, "Invalid starting position.");
            require(p.lapsCompleted() >= 0 && p.lapsCompleted() <= r.scheduledLaps(), "Invalid completed laps.");
            require(p.elapsedMs() == null || (p.elapsedMs() > 0 && p.elapsedMs() <= 9999999999L),
                    "Elapsed time must be positive milliseconds.");
            if (required(p.resultStatus()) == ResultStatus.CLASSIFIED) {
                require(p.finishPosition() != null && p.finishPosition() > 0 && p.finishPosition() <= 999,
                        "A classified entry needs a positive finish position.");
                places.add(p.finishPosition());
                classified++;
            } else {
                require(p.finishPosition() == null, "Only classified drivers can have a finishing place.");
                require(p.resultStatus() != ResultStatus.PENDING || (p.lapsCompleted() == 0 && p.elapsedMs() == null),
                        "Pending drivers cannot have timed laps.");
            }
        }
        unique(drivers, sheet.entries().size());
        unique(cars, sheet.entries().size());
        unique(grid, sheet.entries().size());
        unique(places, classified);
    }

    @Override public RaceSheet saveRace(RaceSheet draft) throws ServiceException {
        return session.write(db -> {
            validate(draft);
            return new RaceDao(db, session.team()).save(draft);
        }, ADMIN, RACE_OFFICIAL);
    }

    @Override public void deleteRace(long key, int revision) throws ServiceException {
        session.write(db -> {
            new RaceDao(db, session.team()).lockDraft(id(key), revision);
            db.execute("delete from race_participation where race_id=?", key);
            db.change("delete from race where race_id=?", key);
            return null;
        }, ADMIN, RACE_OFFICIAL);
    }

    @Override public RaceSheet approveResults(long key, int revision) throws ServiceException {
        return session.write(db -> {
            RaceDao races = new RaceDao(db, session.team());
            races.lockDraft(id(key), revision);
            db.execute("begin approve_race(?,?); end;", key, revision);
            return races.load(key);
        }, RACE_OFFICIAL);
    }

    @Override public List<PitStop> listPitStops(long race, long driver) throws ServiceException {
        return session.read(db -> {
            new RaceDao(db, session.team()).checkEntry(id(race), id(driver));
            return db.list("""
                    select stop_no,lap_no,stopped_at,duration_ms from pit_stop
                    where race_id=? and driver_id=? order by stop_no""",
                    r -> new PitStop(race, driver, r.getInt(1), r.getInt(2),
                            OracleDao.time(r, "stopped_at"), r.getInt(4)), race, driver);
        });
    }

    @Override public PitStop savePitStop(PitStop value, int revision) throws ServiceException {
        return session.write(db -> {
            long race = id(required(value).raceId());
            long driver = id(value.driverId());
            RaceDao races = new RaceDao(db, session.team());
            Race draft = races.lockDraft(race, revision);
            races.checkEntry(race, driver);
            Instant at = time(value.stoppedAt());
            require(!at.isBefore(draft.startsAt()) && value.stopNo() > 0 && value.stopNo() <= 999
                    && value.lapNo() > 0 && value.lapNo() <= draft.scheduledLaps(), "Invalid visit number, time or lap.");
            require(value.durationMs() > 0 && value.durationMs() <= 9999999, "Invalid pit duration.");
            int updated = db.execute("""
                    update pit_stop set lap_no=?,stopped_at=?,duration_ms=?
                    where race_id=? and driver_id=? and stop_no=?""",
                    value.lapNo(), at, value.durationMs(), race, driver, value.stopNo());
            if (updated == 0) {
                db.change("""
                        insert into pit_stop(race_id,driver_id,stop_no,lap_no,stopped_at,duration_ms)
                        values(?,?,?,?,?,?)""", race, driver, value.stopNo(), value.lapNo(), at, value.durationMs());
            }
            return new PitStop(race, driver, value.stopNo(), value.lapNo(), at, value.durationMs());
        });
    }

    @Override public void deletePitStop(long race, long driver, int stop, int revision) throws ServiceException {
        session.write(db -> {
            RaceDao races = new RaceDao(db, session.team());
            races.lockDraft(id(race), revision);
            races.checkEntry(race, id(driver));
            db.change("delete from pit_stop where race_id=? and driver_id=? and stop_no=?", race, driver, stop);
            return null;
        });
    }

    @Override public List<Penalty> listPenalties(long race, long driver) throws ServiceException {
        return session.read(db -> {
            new RaceDao(db, session.team()).checkEntry(id(race), id(driver));
            return db.list("""
                    select penalty_id,issued_at,reason,seconds_added from penalty
                    where race_id=? and driver_id=? order by issued_at,penalty_id""",
                    r -> new Penalty(r.getLong(1), race, driver, OracleDao.time(r, "issued_at"),
                            r.getString(3), r.getInt(4)), race, driver);
        });
    }

    @Override public Penalty savePenalty(Penalty value, int revision) throws ServiceException {
        return session.write(db -> {
            long race = id(required(value).raceId());
            long driver = id(value.driverId());
            RaceDao races = new RaceDao(db, session.team());
            races.lockDraft(race, revision);
            races.checkEntry(race, driver);
            String reason = text(value.reason(), 300);
            Instant at = time(value.issuedAt());
            int seconds = value.secondsAdded();
            require(seconds > 0 && seconds <= 9999, "Enter a positive time penalty.");
            Long key = value.penaltyId();
            if (key == null) key = db.insert("""
                    insert into penalty(race_id,driver_id,issued_at,reason,seconds_added) values(?,?,?,?,?)""",
                    "PENALTY_ID", race, driver, at, reason, seconds);
            else db.change("""
                    update penalty set issued_at=?,reason=?,seconds_added=?
                    where penalty_id=? and race_id=? and driver_id=?""", at, reason, seconds, id(key), race, driver);
            return new Penalty(key, race, driver, at, reason, seconds);
        }, RACE_OFFICIAL);
    }

    @Override public void deletePenalty(long key, int revision) throws ServiceException {
        session.write(db -> {
            long race = db.number("select race_id from penalty where penalty_id=?", id(key));
            new RaceDao(db, session.team()).lockDraft(race, revision);
            db.change("delete from penalty where penalty_id=? and race_id=?", key, race);
            return null;
        }, RACE_OFFICIAL);
    }
}
