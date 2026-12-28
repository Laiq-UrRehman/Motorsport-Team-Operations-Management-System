package services;

import java.util.List;
import models.ServiceException;
import models.Circuit;
import models.Season;
import models.Team;

public interface CatalogService {
    List<Season> listSeasons() throws ServiceException;

    Season saveSeason(Season season) throws ServiceException;

    void deleteSeason(long seasonId) throws ServiceException;

    List<Circuit> findCircuits(String query) throws ServiceException;

    Circuit saveCircuit(Circuit circuit) throws ServiceException;

    void deleteCircuit(long circuitId) throws ServiceException;

    List<Team> findTeams(String query) throws ServiceException;

    Team saveTeam(Team team) throws ServiceException;

    void deleteTeam(long teamId) throws ServiceException;
}
