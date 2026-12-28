package models;

import java.util.List;

public record RaceSheet(
        Race race,
        List<RaceParticipation> entries
) {
    public RaceSheet {
        entries = List.copyOf(entries);
    }
}
