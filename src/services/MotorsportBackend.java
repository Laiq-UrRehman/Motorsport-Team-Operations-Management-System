package services;

import java.util.Locale;
import database.DatabaseConfig;
import database.*;
import models.*;
import models.Role;

public final class MotorsportBackend implements AuthService, AutoCloseable {
    final DatabaseConfig config;
    volatile boolean closed;

    public MotorsportBackend() throws ServiceException {
        config = new DatabaseConfig();
    }

    @Override
    public ChampionshipSession login(String username, char[] password) throws ServiceException {
        try {
            if (closed || username == null || username.isBlank() || username.length() > 60) throw expired();
            var login = OracleDao.transaction(config, true,
                    db -> new AccountDao(db).login(username.strip().toLowerCase(Locale.ROOT)));
            if (!Passwords.matches(login == null ? null : login.hash(), password)
                    || login == null || !login.user().enabled()) throw expired();
            return new Session(this, login.user(), login.version());
        } finally {
            Passwords.clear(password);
        }
    }

    static ServiceException expired() {
        return new ServiceException(ErrorCode.AUTHENTICATION, "Sign-in failed or the session has expired.");
    }

    public void initializeAdmin(char[] password) throws ServiceException {
        try {
            OracleDao.transaction(config, false, db -> {
                db.execute("lock table user_account in exclusive mode");
                AccountDao dao = new AccountDao(db);
                var admin = dao.login("league.admin");
                Checks.require(db.number("""
                        select count(*) from user_account
                        where role_code='ADMIN' and instr(password_hash,'!NO_APP_LOGIN!')<>1""") == 0,
                        "Administrator already initialized.");
                String hash = Passwords.hash(password);
                if (admin == null) dao.create("league.admin", Role.ADMIN, null, true, hash);
                else {
                    Checks.require(admin.user().roleCode() == Role.ADMIN && admin.user().enabled()
                            && admin.hash().startsWith("!NO_APP_LOGIN!"), "Cannot initialize this account.");
                    dao.changePassword(admin.user().accountId(), hash);
                }
                return null;
            });
        } finally {
            Passwords.clear(password);
        }
    }

    public static void main(String[] args) {
        if (args.length != 1 || !"init-admin".equals(args[0]) || System.console() == null) {
            System.err.println("Run MotorsportBackend init-admin in a terminal to provision league.admin.");
            return;
        }
        try (var backend = new MotorsportBackend()) {
            backend.initializeAdmin(System.console().readPassword("New password for league.admin (12+ characters): "));
            System.out.println("Administrator initialized.");
        } catch (ServiceException e) {
            System.err.println(e.getMessage());
            System.exit(1);
        }
    }

    @Override public void close() {
        closed = true;
        config.close();
    }
}
