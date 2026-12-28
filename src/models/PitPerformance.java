package models;

import java.math.BigDecimal;
import java.time.Instant;

public record PitPerformance(
        Long seasonId,
        Long teamId,
        String teamName,
        long stopCount,
        BigDecimal averageMs,
        int fastestMs,
        Instant refreshedAt
) {}
