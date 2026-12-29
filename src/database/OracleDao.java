package database;

import models.*;

import java.sql.*;
import java.time.*;
import java.util.ArrayList;
import java.util.List;
import static models.ErrorCode.*;

public final class OracleDao {
    private final Connection connection;

    private OracleDao(Connection connection) {
        this.connection = connection;
    }

    @FunctionalInterface
    public interface Work<T> {
        T run(OracleDao db) throws SQLException, ServiceException;
    }

    @FunctionalInterface
    public interface Row<T> {
        T map(ResultSet row) throws SQLException;
    }

    public static <T> T transaction(DatabaseConfig config, boolean readOnly, Work<T> work)
            throws ServiceException {
        try (Connection connection = config.open()) {
            connection.setAutoCommit(false);
            OracleDao dao = new OracleDao(connection);
            try {
                if (readOnly) dao.execute("set transaction read only");
                T result = work.run(dao);
                connection.commit();
                return result;
            } catch (SQLException | ServiceException | RuntimeException failure) {
                try {
                    connection.rollback();
                } catch (SQLException rollback) {
                    failure.addSuppressed(rollback);
                }
                throw failure;
            }
        } catch (SQLException failure) {
            throw translate(failure);
        }
    }

    private void bind(PreparedStatement statement, Object... params) throws SQLException {
        for (int i = 0; i < params.length; i++) {
            Object value = params[i];
            if (value instanceof java.io.Reader reader) { statement.setCharacterStream(i+1,reader); continue; }
            if (value instanceof Instant instant) {
                value = LocalDateTime.ofInstant(Instant.ofEpochMilli(instant.toEpochMilli()), ZoneOffset.UTC);
            }
            if (value instanceof Enum<?> e) value = e.name();
            statement.setObject(i + 1, value);
        }
    }

    public static Instant time(ResultSet row, String column) throws SQLException {
        LocalDateTime value = row.getObject(column, LocalDateTime.class);
        return value == null ? null : value.toInstant(ZoneOffset.UTC);
    }

    public <T> List<T> list(String sql, Row<T> mapper, Object... params) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, params);
            statement.setFetchSize(128);
            try (ResultSet rows = statement.executeQuery()) {
                List<T> result = new ArrayList<>();
                while (rows.next()) result.add(mapper.map(rows));
                return result;
            }
        }
    }

    public <T> T one(String sql, Row<T> mapper, Object... params) throws SQLException, ServiceException {
        List<T> found = list(sql, mapper, params);
        if (found.isEmpty()) throw missing();
        if (found.size() != 1) throw new SQLException("Expected one result");
        return found.getFirst();
    }

    public long number(String sql, Object... params) throws SQLException, ServiceException {
        return one(sql, row -> row.getLong(1), params);
    }

    public int execute(String sql, Object... params) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, params);
            return statement.executeUpdate();
        }
    }

    public void change(String sql, Object... params) throws SQLException, ServiceException {
        if (execute(sql, params) != 1) throw missing();
    }

    public long insert(String sql, String generatedColumn, Object... params) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql, new String[]{generatedColumn})) {
            bind(statement, params);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) throw new SQLException("Missing generated key");
                return keys.getLong(1);
            }
        }
    }

    public long addPerson(String first, String last, String email, String kind, String detail,
                          Long team, Integer number, Long supervisor) throws SQLException {
        try (CallableStatement call = connection.prepareCall("{call add_person(?,?,?,?,?,?,?,?,?)}")) {
            call.registerOutParameter(1, Types.NUMERIC);
            call.setNull(1, Types.NUMERIC);
            call.setString(2, first);
            call.setString(3, last);
            call.setString(4, email);
            call.setString(5, kind);
            call.setString(6, detail);
            call.setObject(7, team, Types.NUMERIC);
            call.setObject(8, number, Types.NUMERIC);
            call.setObject(9, supervisor, Types.NUMERIC);
            call.execute();
            return call.getLong(1);
        }
    }

    public static ServiceException missing() {
        return new ServiceException(NOT_FOUND, "The requested record is unavailable.");
    }

    static ServiceException translate(SQLException e) {
        return switch (e.getErrorCode()) {
            case 1 -> new ServiceException(DUPLICATE, "That identifier, seat or position is already in use.");
            case 2292, 20012, 20015 -> new ServiceException(REFERENCED, "Other records still use this item.");
            case 1403, 2291, 20029 -> missing();
            case 20014, 20021 -> new ServiceException(FORBIDDEN, "Only an enabled official can do that.");
            case 20034 -> new ServiceException(AUTHENTICATION, "Sign in again.");
            case 54, 60, 8177, 30006, 20016, 20024, 20025 ->
                    new ServiceException(CONFLICT, "Record locked or changed. Reload before trying again.");
            case 20010 -> new ServiceException(CONFLICT, "This component already has an overlapping installation.");
            case 20005 -> new ServiceException(VALIDATION, "Supervision would create a cycle.");
            case 20022 -> new ServiceException(VALIDATION, "Every entry needs a result before approval.");
            case 20023 -> new ServiceException(VALIDATION, "A pit stop exceeds the driver's completed laps.");
            case 20028 -> new ServiceException(VALIDATION, "Check the active seat and car ownership.");
            case 1400, 1438, 2290, 12899 -> new ServiceException(VALIDATION, "Check required fields and limits.");
            default -> e.getErrorCode() >= 20001 && e.getErrorCode() <= 20032
                    ? new ServiceException(VALIDATION, "The operation violates a championship rule.")
                    : new ServiceException(DATABASE, "Oracle could not complete the operation.");
        };
    }
}
