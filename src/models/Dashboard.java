package models;

public record Dashboard(
        Long seasonId,
        long scheduledRaces,
        long approvedRaces,
        long visibleEntries,
        long visibleCars
) {}
