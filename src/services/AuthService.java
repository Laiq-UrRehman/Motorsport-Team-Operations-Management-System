package services;

import models.ServiceException;

public interface AuthService {
    ChampionshipSession login(String username, char[] password) throws ServiceException;
}
