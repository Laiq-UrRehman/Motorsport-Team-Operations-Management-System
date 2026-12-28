package models;

public record RaceParticipation(
        Long raceId,
        Long driverId,
        Long carId,
        int gridPosition,
        ResultStatus resultStatus,
        Integer finishPosition,
        int lapsCompleted,
        Long elapsedMs
) {}
