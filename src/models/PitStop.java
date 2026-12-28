package models;

import java.time.Instant;

public record PitStop(
        Long raceId,
        Long driverId,
        int stopNo,
        int lapNo,
        Instant stoppedAt,
        int durationMs
) {}
