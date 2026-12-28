package services;

import java.util.List;
import models.ServiceException;
import models.UserAccount;

public interface AccountService {
    List<UserAccount> listAccounts() throws ServiceException;

    UserAccount createAccount(UserAccount account, char[] password) throws ServiceException;

    UserAccount setEnabled(long accountId, boolean enabled) throws ServiceException;

    void resetPassword(long accountId, char[] newPassword) throws ServiceException;
}
