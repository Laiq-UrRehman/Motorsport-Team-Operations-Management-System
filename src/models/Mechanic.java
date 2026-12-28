package models;

import java.util.List;

public record Mechanic(
        Long personnelId,
        String firstName,
        String lastName,
        String email,
        List<String> phones,
        Long teamId,
        String qualification
) implements Personnel {
    public Mechanic {
        phones = List.copyOf(phones);
    }
}
