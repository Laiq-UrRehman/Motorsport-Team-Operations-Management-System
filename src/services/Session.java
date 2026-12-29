package services;

import java.util.Arrays;
import database.OracleDao;
import models.*;

final class Session implements ChampionshipSession {
    private final MotorsportBackend backend;
    private final UserAccount user;
    private final long version;
    private volatile boolean closed;

    Session(MotorsportBackend backend, UserAccount user, long version) {
        this.backend = backend;
        this.user = user;
        this.version = version;
    }

    @Override public UserAccount currentUser() { return user; }
    @Override public CatalogService catalog() { return new Catalog(this); }
    @Override public AccountService accounts() { return new Accounts(this); }
    @Override public FormulaOne formulaOne() { return new FormulaOne(this,backend.config); }
    @Override public GarageService garage() { return new Garage(this); }
    @Override public RosterService roster() { return new Roster(this); }
    @Override public RaceService races() { return new Races(this); }
    @Override public ReportService reports() { return new Reports(this, backend.config); }
    @Override public void close() { closed = true; }

    Long team() { return user.teamId(); }

    void checkTeam(Long owner) throws ServiceException {
        Checks.id(owner);
        if (team() != null && !team().equals(owner)) throw OracleDao.missing();
    }

    void permit(Role... allowed) throws ServiceException {
        if (closed || backend.closed) throw MotorsportBackend.expired();
        if (allowed.length > 0 && !Arrays.asList(allowed).contains(user.roleCode())) {
            throw new ServiceException(ErrorCode.FORBIDDEN, "You do not have permission for this operation.");
        }
    }

    <T> T read(OracleDao.Work<T> work, Role... roles) throws ServiceException {
        permit(roles);
        return OracleDao.transaction(backend.config, true, db -> {
            if (db.number("""
                    select count(*) from user_account where account_id=? and session_version=? and enabled=1""",
                    user.accountId(), version) != 1) throw MotorsportBackend.expired();
            return work.run(db);
        });
    }

    <T> T write(OracleDao.Work<T> work, Role... roles) throws ServiceException {
        permit(roles);
        return OracleDao.transaction(backend.config, false, db -> {
            db.execute("begin mc_actor.bind_login(?,?); end;", user.accountId(), version);
            T result = work.run(db);
            if (closed || backend.closed) throw MotorsportBackend.expired();
            return result;
        });
    }
}
