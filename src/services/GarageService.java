package services;

import java.util.List;
import models.ServiceException;
import models.Car;
import models.Component;
import models.ComponentInstallation;
import models.MaintenanceRecord;

public interface GarageService {
    List<Car> findCars(String query) throws ServiceException;

    Car saveCar(Car car) throws ServiceException;

    void deleteCar(long carId) throws ServiceException;

    List<Component> findComponents(String query) throws ServiceException;

    Component saveComponent(Component component) throws ServiceException;

    void deleteComponent(long componentId) throws ServiceException;

    List<ComponentInstallation> listInstallations(long carId) throws ServiceException;

    ComponentInstallation saveInstallation(ComponentInstallation installation) throws ServiceException;

    void deleteInstallation(long installationId) throws ServiceException;

    List<MaintenanceRecord> listMaintenance(long carId) throws ServiceException;

    MaintenanceRecord saveMaintenance(MaintenanceRecord record) throws ServiceException;

    void deleteMaintenance(long maintenanceId) throws ServiceException;
}
