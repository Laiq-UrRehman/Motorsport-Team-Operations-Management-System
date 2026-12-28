package services;

import java.util.List;
import models.ServiceException;
import models.Penalty;
import models.PitStop;
import models.Race;
import models.RaceSheet;

public interface RaceService {
    List<Race> findRaces(long seasonId, String query) throws ServiceException;

    RaceSheet loadRace(long raceId) throws ServiceException;

    RaceSheet saveRace(RaceSheet draft) throws ServiceException;

    void deleteRace(long raceId, int revision) throws ServiceException;

    RaceSheet approveResults(long raceId, int revision) throws ServiceException;

    List<PitStop> listPitStops(long raceId, long driverId) throws ServiceException;

    PitStop savePitStop(PitStop stop, int revision) throws ServiceException;

    void deletePitStop(long raceId, long driverId, int stopNo, int revision) throws ServiceException;

    List<Penalty> listPenalties(long raceId, long driverId) throws ServiceException;

    Penalty savePenalty(Penalty penalty, int revision) throws ServiceException;

    void deletePenalty(long penaltyId, int revision) throws ServiceException;
}
