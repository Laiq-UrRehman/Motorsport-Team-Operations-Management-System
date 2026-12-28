package services;

import java.util.List;
import java.util.Locale;
import database.AccountDao;
import models.ServiceException;
import models.*;
import static models.Role.*;
import static services.Checks.*;

final class Accounts implements AccountService {
    private final Session session;
    Accounts(Session session) { this.session = session; }

    @Override public List<UserAccount> listAccounts() throws ServiceException {
        return session.read(db -> new AccountDao(db).all(), ADMIN);
    }

    @Override public UserAccount createAccount(UserAccount account, char[] password) throws ServiceException {
        try {
            return session.write(db -> {
                require(required(account).accountId() == null, "A new account must have no ID.");
                String name = text(account.username(), 60).toLowerCase(Locale.ROOT);
                require(name.matches("[a-z0-9][a-z0-9._-]*"), "Invalid username.");
                Role role = required(account.roleCode());
                require((role == TEAM_MANAGER) == (account.teamId() != null), "Only managers require a team.");
                if (account.teamId() != null) id(account.teamId());
                return new AccountDao(db).create(name, role, account.teamId(), account.enabled(), Passwords.hash(password));
            }, ADMIN);
        } finally {
            Passwords.clear(password);
        }
    }

    @Override public UserAccount setEnabled(long accountId, boolean enabled) throws ServiceException {
        return session.write(db -> {
            require(enabled || accountId != session.currentUser().accountId(), "Cannot disable your own account.");
            db.change("update user_account set enabled=? where account_id=?", enabled ? 1 : 0, id(accountId));
            return new AccountDao(db).find(accountId);
        }, ADMIN);
    }

    @Override public void resetPassword(long accountId, char[] password) throws ServiceException {
        try {
            session.write(db -> {
                new AccountDao(db).changePassword(id(accountId), Passwords.hash(password));
                return null;
            }, ADMIN);
        } finally {
            Passwords.clear(password);
        }
    }
}
