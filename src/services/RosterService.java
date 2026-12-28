package services;

import java.util.List;
import models.ServiceException;
import models.DriverRegistration;
import models.Personnel;
import models.Season;

public interface RosterService {
    List<Personnel> findPersonnel(long seasonId, String query) throws ServiceException;

    Personnel savePersonnel(Personnel person) throws ServiceException;

    void deletePersonnel(long personnelId) throws ServiceException;

    List<DriverRegistration> listRegistrations(long seasonId) throws ServiceException;

    DriverRegistration saveRegistration(DriverRegistration registration) throws ServiceException;

    void deleteRegistration(long seasonId, long driverId) throws ServiceException;
}
