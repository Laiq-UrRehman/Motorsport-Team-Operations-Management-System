package database;

import java.sql.*;
import java.util.*;
import org.bson.Document;
import models.ServiceException;
import models.ResultStatus;
import models.ChampionshipPoints;

public final class OracleSnapshot {
    final Map<String,List<Document>> collections = new LinkedHashMap<>();
    long starts;
    long points;

    private OracleSnapshot() {}

    private static String camelCase(String column) {
        String[] words = column.toLowerCase(Locale.ROOT).split("_");
        StringBuilder out = new StringBuilder(words[0]);
        for (int i = 1; i < words.length; i++) {
            out.append(Character.toUpperCase(words[i].charAt(0))).append(words[i].substring(1));
        }
        return out.toString();
    }

    private static Document document(ResultSet r) throws SQLException {
        ResultSetMetaData meta = r.getMetaData();
        Document doc = new Document();
        for (int i = 1; i <= meta.getColumnCount(); i++) {
            String column = meta.getColumnLabel(i);
            String field = camelCase(column);
            Object value;
            if (r.getObject(i) == null) value = null;
            else if (field.endsWith("Id") || field.equals("approvedBy") || field.equals("elapsedMs")) {
                value = r.getLong(i);
            } else if (field.endsWith("At")) value = java.util.Date.from(OracleDao.time(r, column));
            else if (field.equals("enabled")) value = r.getBoolean(i);
            else if (meta.getColumnType(i) == Types.NUMERIC || meta.getColumnType(i) == Types.DECIMAL) {
                value = r.getInt(i);
            } else value = r.getString(i);
            doc.put(field, value);
        }
        return doc;
    }

    private static Map<Long,Document> index(List<Document> rows, String key) {
        Map<Long,Document> result = new HashMap<>();
        for (Document row : rows) result.put(row.getLong(key), row);
        return result;
    }

    public static OracleSnapshot read(OracleDao db) throws SQLException, ServiceException {
        OracleSnapshot export = new OracleSnapshot();
        var data = export.collections;
        data.put("seasons", db.list("select * from season", OracleSnapshot::document));
        data.put("circuits", db.list("select * from circuit", OracleSnapshot::document));
        data.put("teams", db.list("select * from team", OracleSnapshot::document));
        data.put("accounts", db.list("""
                select account_id,username,role_code,team_id,enabled from user_account""", OracleSnapshot::document));
        data.put("cars", db.list("select * from car", OracleSnapshot::document));
        data.put("components", db.list("select * from component", OracleSnapshot::document));
        data.put("installations", db.list("select * from component_installation", OracleSnapshot::document));
        data.put("maintenance", db.list("select * from maintenance_record", OracleSnapshot::document));
        data.put("personnel", staff(db));
        data.put("races", export.events(db));
        if (db.number("select count(*) from v_approved_results") != export.starts
                || db.number("select nvl(sum(points),0) from v_approved_results") != export.points) {
            throw new SQLException("Scoring reconciliation failed");
        }
        return export;
    }

    private static List<Document> staff(OracleDao db) throws SQLException {
        var people = db.list("select * from personnel", OracleSnapshot::document);
        var byId = index(people, "personnelId");
        for (var person : people) person.append("phones", new ArrayList<String>());
        for (var phone : db.list("select * from personnel_phone order by phone_number", OracleSnapshot::document)) {
            byId.get(phone.getLong("personnelId")).getList("phones", String.class).add(phone.getString("phoneNumber"));
        }
        for (String kind : List.of("DRIVER", "ENGINEER", "MECHANIC")) {
            for (var details : db.list("select * from " + kind, OracleSnapshot::document)) {
                var person = byId.get(details.remove("personnelId"));
                if (person.containsKey("kind")) throw new SQLException("Ambiguous staff identity");
                if (kind.equals("DRIVER")) details.append("registrations", new ArrayList<Document>());
                person.append("kind", kind).append("details", details);
            }
        }
        for (var seat : db.list("select * from driver_registration order by season_id", OracleSnapshot::document)) {
            var details = byId.get(seat.remove("driverId")).get("details", Document.class);
            details.getList("registrations", Document.class).add(seat);
        }
        return people;
    }

    private record EntryKey(long race, long driver) {}

    private List<Document> events(OracleDao db) throws SQLException, ServiceException {
        var races = db.list("select * from race", OracleSnapshot::document);
        var byId = index(races, "raceId");
        Map<EntryKey,Document> entries = new HashMap<>();
        for (var race : races) race.append("entries", new ArrayList<Document>());
        for (var entry : db.list("""
                select race_id,driver_id,team_id,car_id,grid_position,result_status,finish_position,laps_completed,elapsed_ms
                from v_official_entries order by race_id,grid_position""", OracleSnapshot::document)) {
            long raceId = (Long) entry.remove("raceId");
            var race = byId.get(raceId);
            entry.append("stops", new ArrayList<Document>()).append("penalties", new ArrayList<Document>());
            race.getList("entries", Document.class).add(entry);
            entries.put(new EntryKey(raceId, entry.getLong("driverId")), entry);
            if (race.getDate("approvedAt") != null) {
                starts++;
                points += ChampionshipPoints.forResult(ResultStatus.valueOf(entry.getString("resultStatus")),
                        entry.getInteger("finishPosition"));
            }
        }
        if (entries.size() != db.number("select count(*) from race_participation")) {
            throw new SQLException("Incomplete registration mapping");
        }
        attach(entries, "stops", db.list("select * from pit_stop order by stop_no", OracleSnapshot::document));
        attach(entries, "penalties", db.list("select * from penalty order by issued_at,penalty_id", OracleSnapshot::document));
        return races;
    }

    private void attach(Map<EntryKey,Document> entries, String field, List<Document> rows) throws SQLException {
        for (Document row : rows) {
            var entry = entries.get(new EntryKey((Long) row.remove("raceId"), (Long) row.remove("driverId")));
            if (entry == null) throw new SQLException("Orphan incident");
            entry.getList(field, Document.class).add(row);
        }
    }
}
