package services;

import java.time.Instant;
import java.util.List;
import database.DatabaseConfig;
import database.*;
import models.ServiceException;
import models.*;
import static models.Role.ADMIN;
import static services.Checks.id;

final class Reports implements ReportService {
    private final Session session;
    private final DatabaseConfig config;

    Reports(Session session, DatabaseConfig config) {
        this.session = session;
        this.config = config;
    }

    @Override public Dashboard dashboard(long seasonId) throws ServiceException {
        return session.read(db -> db.one("""
                select s.season_id,
                  (select count(*) from race r where r.season_id=s.season_id) scheduled,
                  (select count(*) from race r where r.season_id=s.season_id and r.approved_at is not null) approved,
                  (select count(*) from v_official_entries e where e.season_id=s.season_id
                    and e.team_id=nvl(?,e.team_id)) entries,
                  (select count(*) from car c where c.team_id=nvl(?,c.team_id)) cars
                from season s where s.season_id=?""",
                r -> new Dashboard(seasonId, r.getLong(2), r.getLong(3), r.getLong(4), r.getLong(5)),
                session.team(), session.team(), id(seasonId)));
    }

    @Override public List<DriverStanding> driverStandings(long seasonId) throws ServiceException {
        return session.read(db -> db.list("""
                select rank_no,driver_id,driver_name,team_id,team_name,starts,wins,points
                from v_driver_standings where season_id=? and team_id=nvl(?,team_id) order by rank_no,driver_id""",
                r -> new DriverStanding(seasonId, r.getInt(1), r.getLong(2), r.getString(3), r.getLong(4),
                        r.getString(5), r.getLong(6), r.getLong(7), r.getLong(8)), id(seasonId), session.team()));
    }

    @Override public List<TeamStanding> teamStandings(long seasonId) throws ServiceException {
        return session.read(db -> db.list("""
                select rank_no,team_id,team_name,starts,wins,points from v_team_standings
                where season_id=? and team_id=nvl(?,team_id) order by rank_no,team_id""",
                r -> new TeamStanding(seasonId, r.getInt(1), r.getLong(2), r.getString(3),
                        r.getLong(4), r.getLong(5), r.getLong(6)), id(seasonId), session.team()));
    }

    @Override public List<PitPerformance> pitPerformance(long seasonId) throws ServiceException {
        return session.read(db -> new AnalyticsDao(config.mongo()).performance(id(seasonId), session.team()));
    }

    @Override public Instant refreshAnalytics() throws ServiceException {
        synchronized (config) {
            String previous = session.read(db -> new AnalyticsDao(config.mongo()).currentBatch(), ADMIN);
            var snapshot = session.read(OracleSnapshot::read, ADMIN);
            return session.read(db -> new AnalyticsDao(config.mongo()).publish(snapshot, previous), ADMIN);
        }
    }
}
