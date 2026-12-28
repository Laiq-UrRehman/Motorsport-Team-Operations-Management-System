package models;

public record TeamStanding(
        Long seasonId,
        int rank,
        Long teamId,
        String teamName,
        long starts,
        long wins,
        long points
) {}
