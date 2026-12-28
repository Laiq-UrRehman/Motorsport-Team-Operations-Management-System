package database;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.*;
import models.*;
import static database.OracleDao.time;

public final class RaceDao {
    private final OracleDao db;
    private final Long team;

    public RaceDao(OracleDao db, Long team) {
        this.db = db;
        this.team = team;
    }

    private static Race header(ResultSet r) throws SQLException {
        return new Race(r.getLong("race_id"), r.getLong("season_id"), r.getLong("circuit_id"),
                r.getInt("round_no"), r.getString("race_name"), time(r, "starts_at"),
                r.getInt("scheduled_laps"), r.getInt("revision"), r.getObject("approved_by", Long.class),
                time(r, "approved_at"));
    }

    public List<Race> search(long season, String pattern) throws SQLException {
        return db.list("""
                select r.* from race r join circuit c on c.circuit_id=r.circuit_id
                where r.season_id=? and lower(r.race_name||' '||c.circuit_code) like ? escape '!'
                order by r.starts_at,r.race_id""", RaceDao::header, season, pattern);
    }

    public RaceSheet load(long key) throws SQLException, ServiceException {
        Race race = db.one("select * from race where race_id=?", RaceDao::header, key);
        var entries = db.list("""
                select * from v_official_entries where race_id=? and team_id=nvl(?,team_id)
                order by grid_position""", r -> new RaceParticipation(key, r.getLong("driver_id"),
                r.getLong("car_id"), r.getInt("grid_position"), ResultStatus.valueOf(r.getString("result_status")),
                r.getObject("finish_position", Integer.class), r.getInt("laps_completed"),
                r.getObject("elapsed_ms", Long.class)), key, team);
        return new RaceSheet(race, entries);
    }

    public Race lockDraft(long key, int revision) throws SQLException, ServiceException {
        Race race = db.one("select * from race where race_id=? for update wait 5", RaceDao::header, key);
        if (race.approvedAt() != null || race.revision() != revision) {
            throw new ServiceException(ErrorCode.CONFLICT, "This race was changed or approved. Reload it.");
        }
        return race;
    }

    public void checkEntry(long race, long driver) throws SQLException, ServiceException {
        db.number("""
                select driver_id from v_official_entries
                where race_id=? and driver_id=? and team_id=nvl(?,team_id)""", race, driver, team);
    }

    private long saveHeader(Race r) throws SQLException, ServiceException {
        if (r.raceId() == null) {
            return db.insert("""
                    insert into race(season_id,circuit_id,round_no,race_name,starts_at,scheduled_laps)
                    values(?,?,?,?,?,?)""", "RACE_ID", r.seasonId(), r.circuitId(), r.roundNo(),
                    r.raceName().strip(), r.startsAt(), r.scheduledLaps());
        }
        Race old = lockDraft(r.raceId(), r.revision());
        if (r.scheduledLaps() < old.scheduledLaps()) {
            db.execute("""
                    update race_participation set laps_completed=?
                    where race_id=? and laps_completed>?""", r.scheduledLaps(), r.raceId(), r.scheduledLaps());
        }
        db.change("""
                update race set season_id=?,circuit_id=?,round_no=?,race_name=?,starts_at=?,scheduled_laps=?
                where race_id=?""", r.seasonId(), r.circuitId(), r.roundNo(), r.raceName().strip(),
                r.startsAt(), r.scheduledLaps(), r.raceId());
        return r.raceId();
    }

    public RaceSheet save(RaceSheet sheet) throws SQLException, ServiceException {
        long key = saveHeader(sheet.race());
        var previous = new HashSet<>(db.list("select driver_id from race_participation where race_id=?",
                r -> r.getLong(1), key));
        var submitted = new TreeMap<Long, RaceParticipation>();
        for (var entry : sheet.entries()) submitted.put(entry.driverId(), entry);

        db.execute("set constraints uq1_race_participation, uq2_race_participation deferred");
        for (long driver : previous) {
            if (!submitted.containsKey(driver)) {
                db.change("delete from race_participation where race_id=? and driver_id=?", key, driver);
            }
        }
        db.execute("""
                update race_participation set result_status='DNF',finish_position=null
                where race_id=? and result_status='CLASSIFIED'""", key);
        for (RaceParticipation p : submitted.values()) {
            if (previous.contains(p.driverId())) {
                db.change("""
                        update race_participation set car_id=?,grid_position=?,result_status=?,
                            finish_position=?,laps_completed=?,elapsed_ms=? where race_id=? and driver_id=?""",
                        p.carId(), p.gridPosition(), p.resultStatus(), p.finishPosition(), p.lapsCompleted(),
                        p.elapsedMs(), key, p.driverId());
            } else {
                db.change("""
                        insert into race_participation(race_id,driver_id,car_id,grid_position,result_status,
                            finish_position,laps_completed,elapsed_ms) values(?,?,?,?,?,?,?,?)""",
                        key, p.driverId(), p.carId(), p.gridPosition(), p.resultStatus(), p.finishPosition(),
                        p.lapsCompleted(), p.elapsedMs());
            }
        }
        db.execute("set constraints uq1_race_participation, uq2_race_participation immediate");
        return load(key);
    }
}
