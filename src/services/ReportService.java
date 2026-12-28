package services;

import java.time.Instant;
import java.util.List;
import models.ServiceException;
import models.Dashboard;
import models.DriverStanding;
import models.PitPerformance;
import models.TeamStanding;

public interface ReportService {
    Dashboard dashboard(long seasonId) throws ServiceException;

    List<DriverStanding> driverStandings(long seasonId) throws ServiceException;

    List<TeamStanding> teamStandings(long seasonId) throws ServiceException;

    List<PitPerformance> pitPerformance(long seasonId) throws ServiceException;

    Instant refreshAnalytics() throws ServiceException;
}
