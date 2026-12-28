package models;

public record DriverRegistration(
        Long seasonId,
        Long driverId,
        Long teamId,
        Integer activeSeat
) {}
