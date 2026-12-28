package database;

import java.sql.*;
import java.util.List;
import models.ServiceException;
import models.*;

public final class AccountDao {
    private static final String PROJECTION = "account_id,username,role_code,team_id,enabled";
    private final OracleDao db;

    public AccountDao(OracleDao db) {
        this.db = db;
    }

    private static UserAccount account(ResultSet row) throws SQLException {
        return new UserAccount(row.getLong("account_id"), row.getString("username"),
                Role.valueOf(row.getString("role_code")), row.getObject("team_id", Long.class),
                row.getInt("enabled") == 1);
    }

    public record Login(UserAccount user, long version, String hash) {
        @Override public String toString() { return "Login[redacted]"; }
    }

    public Login login(String username) throws SQLException {
        var rows = db.list("select " + PROJECTION + ",password_hash,session_version from user_account where username=?",
                r -> new Login(account(r), r.getLong("session_version"), r.getString("password_hash")), username);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    public List<UserAccount> all() throws SQLException {
        return db.list("select " + PROJECTION + " from user_account order by account_id", AccountDao::account);
    }

    public UserAccount find(long key) throws SQLException, ServiceException {
        return db.one("select " + PROJECTION + " from user_account where account_id=?", AccountDao::account, key);
    }

    public UserAccount create(String name, Role role, Long team, boolean enabled, String hash)
            throws SQLException, ServiceException {
        long key = db.insert("""
                insert into user_account(username,role_code,team_id,enabled,password_hash)
                values(?,?,?,?,?)""", "ACCOUNT_ID", name, role, team, enabled ? 1 : 0, hash);
        return find(key);
    }

    public void changePassword(long key, String hash) throws SQLException, ServiceException {
        db.change("update user_account set password_hash=? where account_id=?", hash, key);
    }
}
