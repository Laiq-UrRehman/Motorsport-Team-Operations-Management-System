package services;

import java.time.Instant;
import java.util.List;
import java.sql.SQLException;
import database.OracleDao;
import models.ServiceException;
import models.*;
import static models.Role.*;
import static services.Checks.*;

final class Garage implements GarageService {
    private final Session session;
    Garage(Session session) { this.session = session; }

    private long owner(OracleDao db, Long carId) throws SQLException, ServiceException {
        return db.number("select team_id from car where car_id=? and team_id=nvl(?,team_id)",
                id(carId), session.team());
    }

    @Override public List<Car> findCars(String query) throws ServiceException {
        return session.read(db -> db.list("""
                select car_id,team_id,chassis_no,model_name from car where team_id=nvl(?,team_id)
                and lower(chassis_no||' '||model_name) like ? escape '!' order by car_id""",
                r -> new Car(r.getLong(1), r.getLong(2), r.getString(3), r.getString(4)),
                session.team(), search(query)));
    }

    @Override public Car saveCar(Car value) throws ServiceException {
        return session.write(db -> {
            session.checkTeam(required(value).teamId());
            String serial = code(value.chassisNo(), 32);
            String model = text(value.modelName(), 80);
            Long key = value.carId();
            if (key == null) key = db.insert("insert into car(team_id,chassis_no,model_name) values(?,?,?)",
                    "CAR_ID", value.teamId(), serial, model);
            else db.change("update car set chassis_no=?,model_name=? where car_id=? and team_id=?",
                    serial, model, id(key), value.teamId());
            return new Car(key, value.teamId(), serial, model);
        }, ADMIN, TEAM_MANAGER);
    }

    @Override public void deleteCar(long key) throws ServiceException {
        session.write(db -> {
            db.change("delete from car where car_id=? and team_id=nvl(?,team_id)", id(key), session.team());
            return null;
        }, ADMIN, TEAM_MANAGER);
    }

    @Override public List<Component> findComponents(String query) throws ServiceException {
        return session.read(db -> db.list("""
                select component_id,team_id,serial_no,part_type from component where team_id=nvl(?,team_id)
                and lower(serial_no||' '||part_type) like ? escape '!' order by component_id""",
                r -> new Component(r.getLong(1), r.getLong(2), r.getString(3), r.getString(4)),
                session.team(), search(query)), ADMIN, TEAM_MANAGER);
    }

    @Override public Component saveComponent(Component value) throws ServiceException {
        return session.write(db -> {
            session.checkTeam(required(value).teamId());
            String serial = code(value.serialNo(), 40);
            String type = text(value.partType(), 60);
            Long key = value.componentId();
            if (key == null) key = db.insert("insert into component(team_id,serial_no,part_type) values(?,?,?)",
                    "COMPONENT_ID", value.teamId(), serial, type);
            else db.change("update component set serial_no=?,part_type=? where component_id=? and team_id=?",
                    serial, type, id(key), value.teamId());
            return new Component(key, value.teamId(), serial, type);
        }, ADMIN, TEAM_MANAGER);
    }

    @Override public void deleteComponent(long key) throws ServiceException {
        session.write(db -> {
            db.change("delete from component where component_id=? and team_id=nvl(?,team_id)", id(key), session.team());
            return null;
        }, ADMIN, TEAM_MANAGER);
    }

    @Override public List<ComponentInstallation> listInstallations(long carId) throws ServiceException {
        return session.read(db -> {
            owner(db, carId);
            return db.list("""
                    select installation_id,component_id,installed_at,removed_at from component_installation
                    where car_id=? order by installed_at desc,installation_id""",
                    r -> new ComponentInstallation(r.getLong(1), r.getLong(2), carId,
                            OracleDao.time(r,"installed_at"), OracleDao.time(r,"removed_at")), carId);
        }, ADMIN, TEAM_MANAGER);
    }

    @Override public ComponentInstallation saveInstallation(ComponentInstallation value) throws ServiceException {
        return session.write(db -> {
            long team = owner(db, required(value).carId());
            long part = id(value.componentId());
            db.number("select component_id from component where component_id=? and team_id=? for update", part, team);
            Instant start = time(value.installedAt());
            Instant end = value.removedAt() == null ? null : time(value.removedAt());
            require(end == null || start.isBefore(end), "Removal must follow installation.");
            Long key = value.installationId();
            if (key == null) key = db.insert("""
                    insert into component_installation(component_id,car_id,installed_at,removed_at)
                    values(?,?,?,?)""", "INSTALLATION_ID", part, value.carId(), start, end);
            else db.change("""
                    update component_installation set installed_at=?,removed_at=?
                    where installation_id=? and component_id=? and car_id=?""",
                    start, end, id(key), part, value.carId());
            return new ComponentInstallation(key, part, value.carId(), start, end);
        }, ADMIN, TEAM_MANAGER);
    }

    @Override public void deleteInstallation(long key) throws ServiceException {
        session.write(db -> {
            db.change("""
                    delete from component_installation where installation_id=?
                    and car_id in (select car_id from car where team_id=nvl(?,team_id))""", id(key), session.team());
            return null;
        }, ADMIN, TEAM_MANAGER);
    }

    @Override public List<MaintenanceRecord> listMaintenance(long carId) throws ServiceException {
        return session.read(db -> {
            owner(db, carId);
            return db.list("""
                    select maintenance_id,mechanic_id,performed_at,work_summary from maintenance_record
                    where car_id=? order by performed_at desc,maintenance_id""",
                    r -> new MaintenanceRecord(r.getLong(1), carId, r.getLong(2),
                            OracleDao.time(r, "performed_at"), r.getString(4)), carId);
        }, ADMIN, TEAM_MANAGER);
    }

    @Override public MaintenanceRecord saveMaintenance(MaintenanceRecord value) throws ServiceException {
        return session.write(db -> {
            long team = owner(db, required(value).carId());
            long mechanic = id(value.mechanicId());
            db.number("select personnel_id from mechanic where personnel_id=? and team_id=?", mechanic, team);
            Instant at = time(value.performedAt());
            String summary = text(value.workSummary(), 500);
            Long key = value.maintenanceId();
            if (key == null) key = db.insert("""
                    insert into maintenance_record(car_id,mechanic_id,performed_at,work_summary) values(?,?,?,?)""",
                    "MAINTENANCE_ID", value.carId(), mechanic, at, summary);
            else db.change("""
                    update maintenance_record set mechanic_id=?,performed_at=?,work_summary=?
                    where maintenance_id=? and car_id=?""", mechanic, at, summary, id(key), value.carId());
            return new MaintenanceRecord(key, value.carId(), mechanic, at, summary);
        }, ADMIN, TEAM_MANAGER);
    }

    @Override public void deleteMaintenance(long key) throws ServiceException {
        session.write(db -> {
            db.change("""
                    delete from maintenance_record where maintenance_id=?
                    and car_id in (select car_id from car where team_id=nvl(?,team_id))""", id(key), session.team());
            return null;
        }, ADMIN, TEAM_MANAGER);
    }
}
