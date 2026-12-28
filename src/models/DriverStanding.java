package models;

public record DriverStanding(
        Long seasonId,
        int rank,
        Long driverId,
        String driverName,
        Long teamId,
        String teamName,
        long starts,
        long wins,
        long points
) {}
