package services;

import java.util.List;
import models.ServiceException;
import models.*;
import static models.Role.ADMIN;
import static services.Checks.*;

final class Catalog implements CatalogService {
    private final Session session;
    Catalog(Session session) { this.session = session; }

    @Override public List<Season> listSeasons() throws ServiceException {
        return session.read(db -> db.list("select season_id,season_year from season order by season_year desc",
                r -> new Season(r.getLong(1), r.getInt(2))));
    }

    @Override public Season saveSeason(Season value) throws ServiceException {
        return session.write(db -> {
            int year = required(value).seasonYear();
            require(year >= 1900 && year <= 9999, "Enter a year between 1900 and 9999.");
            Long key = value.seasonId();
            if (key == null) key = db.insert("insert into season(season_year) values(?)", "SEASON_ID", year);
            else db.change("update season set season_year=? where season_id=?", year, id(key));
            return new Season(key, year);
        }, ADMIN);
    }

    @Override public void deleteSeason(long key) throws ServiceException {
        session.write(db -> {
            db.change("delete from season where season_id=?", id(key));
            return null;
        }, ADMIN);
    }

    @Override public List<Circuit> findCircuits(String query) throws ServiceException {
        return session.read(db -> db.list("""
                select circuit_id,circuit_code,circuit_name,city,country,length_m from circuit
                where lower(circuit_code||' '||circuit_name||' '||city||' '||country) like ? escape '!'
                order by circuit_id""", r -> new Circuit(r.getLong(1), r.getString(2), r.getString(3),
                r.getString(4), r.getString(5), r.getInt(6)), search(query)));
    }

    @Override public Circuit saveCircuit(Circuit value) throws ServiceException {
        return session.write(db -> {
            String code = code(required(value).circuitCode(), 12);
            String name = text(value.circuitName(), 100);
            String city = text(value.city(), 80);
            String country = text(value.country(), 80);
            int length = value.lengthM();
            require(length > 0 && length <= 99999, "Check the circuit length in metres.");
            Long key = value.circuitId();
            if (key == null) key = db.insert("""
                    insert into circuit(circuit_code,circuit_name,city,country,length_m) values(?,?,?,?,?)""",
                    "CIRCUIT_ID", code, name, city, country, length);
            else db.change("""
                    update circuit set circuit_code=?,circuit_name=?,city=?,country=?,length_m=? where circuit_id=?""",
                    code, name, city, country, length, id(key));
            return new Circuit(key, code, name, city, country, length);
        }, ADMIN);
    }

    @Override public void deleteCircuit(long key) throws ServiceException {
        session.write(db -> {
            db.change("delete from circuit where circuit_id=?", id(key));
            return null;
        }, ADMIN);
    }

    @Override public List<Team> findTeams(String query) throws ServiceException {
        return session.read(db -> db.list("""
                select team_id,team_code,team_name,country from team
                where team_id=nvl(?,team_id) and lower(team_code||' '||team_name||' '||country) like ? escape '!'
                order by team_id""", r -> new Team(r.getLong(1), r.getString(2), r.getString(3), r.getString(4)),
                session.team(), search(query)));
    }

    @Override public Team saveTeam(Team value) throws ServiceException {
        return session.write(db -> {
            String code = code(required(value).teamCode(), 12);
            String name = text(value.teamName(), 100);
            String country = text(value.country(), 80);
            Long key = value.teamId();
            if (key == null) key = db.insert("insert into team(team_code,team_name,country) values(?,?,?)",
                    "TEAM_ID", code, name, country);
            else db.change("update team set team_code=?,team_name=?,country=? where team_id=?",
                    code, name, country, id(key));
            return new Team(key, code, name, country);
        }, ADMIN);
    }

    @Override public void deleteTeam(long key) throws ServiceException {
        session.write(db -> {
            db.change("delete from team where team_id=?", id(key));
            return null;
        }, ADMIN);
    }
}
