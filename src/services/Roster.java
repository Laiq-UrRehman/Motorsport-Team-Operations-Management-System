package services;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.*;
import database.OracleDao;
import models.ServiceException;
import models.*;
import static models.Role.*;
import static services.Checks.*;

final class Roster implements RosterService {
    private final Session session;
    Roster(Session session) { this.session = session; }

    private static final String PEOPLE = """
            select p.personnel_id,p.first_name,p.last_name,p.email,d.licence_no,d.racing_number,
                   e.team_id engineering_team,e.specialty,e.supervisor_id,m.team_id workshop_team,
                   m.qualification,ph.phone_number
            from personnel p
            left join driver d on d.personnel_id=p.personnel_id
            left join engineer e on e.personnel_id=p.personnel_id
            left join mechanic m on m.personnel_id=p.personnel_id
            left join personnel_phone ph on ph.personnel_id=p.personnel_id
            """;

    private static Personnel person(ResultSet r, List<String> phones) throws SQLException {
        long key = r.getLong("personnel_id");
        String first = r.getString("first_name");
        String last = r.getString("last_name");
        String email = r.getString("email");
        if (r.getString("licence_no") != null) {
            return new Driver(key, first, last, email, phones, r.getString("licence_no"), r.getInt("racing_number"));
        }
        if (r.getString("specialty") != null) {
            return new Engineer(key, first, last, email, phones, r.getLong("engineering_team"),
                    r.getString("specialty"), r.getObject("supervisor_id", Long.class));
        }
        if (r.getString("qualification") == null) throw new SQLException("Incomplete staff identity");
        return new Mechanic(key, first, last, email, phones, r.getLong("workshop_team"), r.getString("qualification"));
    }

    private static List<Personnel> people(OracleDao db, String condition, Object... params) throws SQLException {
        Map<Long, List<String>> phones = new HashMap<>();
        Map<Long, Personnel> results = new LinkedHashMap<>();
        db.list(PEOPLE + condition + " order by p.personnel_id,ph.phone_number", r -> {
            long key = r.getLong("personnel_id");
            List<String> numbers = phones.computeIfAbsent(key, k -> new ArrayList<>());
            String phone = r.getString("phone_number");
            if (phone != null) numbers.add(phone);
            results.put(key, person(r, numbers));
            return key;
        }, params);
        return List.copyOf(results.values());
    }

    @Override public List<Personnel> findPersonnel(long seasonId, String query) throws ServiceException {
        return session.read(db -> {
            id(seasonId);
            String match = " where lower(p.first_name||' '||p.last_name||' '||p.email) like ? escape '!'";
            String filter = search(query);
            return switch (session.currentUser().roleCode()) {
                case ADMIN -> people(db, match, filter);
                case RACE_OFFICIAL -> people(db, match + """
                         and exists (select 1 from driver_registration g
                                      where g.driver_id=d.personnel_id and g.season_id=?)""", filter, seasonId);
                case TEAM_MANAGER -> people(db, match + """
                         and (e.team_id=? or m.team_id=? or exists
                             (select 1 from driver_registration g where g.driver_id=d.personnel_id
                              and g.season_id=? and g.team_id=?))""",
                        filter, session.team(), session.team(), seasonId, session.team());
            };
        });
    }

    @Override public Personnel savePersonnel(Personnel person) throws ServiceException {
        return session.write(db -> {
            String first = text(required(person).firstName(), 60);
            String last = text(person.lastName(), 60);
            String email = text(person.email(), 160).toLowerCase(Locale.ROOT);
            require(email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+"), "Check the work email.");
            Set<String> phones = new HashSet<>();
            for (String number : person.phones()) {
                require(number.matches("[+][0-9]{7,15}") && phones.add(number),
                        "Enter distinct international numbers beginning with +.");
            }

            Long key = person.personnelId();
            if (key != null) id(key);
            switch (person) {
                case Driver d -> {
                    session.permit(ADMIN);
                    String licence = code(d.licenceNo(), 30);
                    require(d.racingNumber() > 0 && d.racingNumber() <= 999, "Invalid racing number.");
                    if (key == null) key = db.addPerson(first, last, email, "DRIVER", licence, null, d.racingNumber(), null);
                    else db.change("update driver set licence_no=?,racing_number=? where personnel_id=?",
                            licence, d.racingNumber(), key);
                }
                case Engineer e -> {
                    session.checkTeam(e.teamId());
                    String specialty = text(e.specialty(), 80);
                    if (e.supervisorId() != null) {
                        db.number("select personnel_id from engineer where personnel_id=? and team_id=?",
                                id(e.supervisorId()), e.teamId());
                    }
                    if (key == null) key = db.addPerson(first, last, email, "ENGINEER", specialty,
                            e.teamId(), null, e.supervisorId());
                    else db.change("update engineer set specialty=?,supervisor_id=? where personnel_id=? and team_id=?",
                            specialty, e.supervisorId(), key, e.teamId());
                }
                case Mechanic m -> {
                    session.checkTeam(m.teamId());
                    String skill = text(m.qualification(), 80);
                    if (key == null) key = db.addPerson(first, last, email, "MECHANIC", skill, m.teamId(), null, null);
                    else db.change("update mechanic set qualification=? where personnel_id=? and team_id=?",
                            skill, key, m.teamId());
                }
            }
            if (person.personnelId() != null) {
                db.change("update personnel set first_name=?,last_name=?,email=? where personnel_id=?",
                        first, last, email, key);
                db.execute("delete from personnel_phone where personnel_id=?", key);
            }
            for (String phone : phones) {
                db.change("insert into personnel_phone(personnel_id,phone_number) values(?,?)", key, phone);
            }
            return people(db, "where p.personnel_id=?", key).getFirst();
        }, ADMIN, TEAM_MANAGER);
    }

    @Override public void deletePersonnel(long key) throws ServiceException {
        session.write(db -> {
            int removed = db.execute("delete from engineer where personnel_id=? and team_id=nvl(?,team_id)",
                    id(key), session.team());
            if (removed == 0) removed = db.execute(
                    "delete from mechanic where personnel_id=? and team_id=nvl(?,team_id)", key, session.team());
            if (removed == 0 && session.team() == null) {
                removed = db.execute("delete from driver where personnel_id=?", key);
            }
            if (removed != 1) throw OracleDao.missing();
            db.execute("delete from personnel_phone where personnel_id=?", key);
            db.change("delete from personnel where personnel_id=?", key);
            return null;
        }, ADMIN, TEAM_MANAGER);
    }

    @Override public List<DriverRegistration> listRegistrations(long seasonId) throws ServiceException {
        return session.read(db -> db.list("""
                select driver_id,team_id,active_seat from driver_registration
                where season_id=? and team_id=nvl(?,team_id) order by driver_id""",
                r -> new DriverRegistration(seasonId, r.getLong(1), r.getLong(2), r.getObject(3, Integer.class)),
                id(seasonId), session.team()));
    }

    @Override public DriverRegistration saveRegistration(DriverRegistration value) throws ServiceException {
        return session.write(db -> {
            long season = id(required(value).seasonId());
            long driver = id(value.driverId());
            long team = id(value.teamId());
            Integer seat = value.activeSeat();
            require(seat == null || seat == 1 || seat == 2, "Select seat 1, seat 2 or inactive.");
            int edited = db.execute("""
                    update driver_registration set active_seat=?
                    where season_id=? and driver_id=? and team_id=?""", seat, season, driver, team);
            if (edited == 0) {
                db.change("insert into driver_registration(season_id,driver_id,team_id,active_seat) values(?,?,?,?)",
                        season, driver, team, seat);
            }
            return value;
        }, ADMIN);
    }

    @Override public void deleteRegistration(long seasonId, long driverId) throws ServiceException {
        session.write(db -> {
            db.change("delete from driver_registration where season_id=? and driver_id=?", id(seasonId), id(driverId));
            return null;
        }, ADMIN);
    }
}
