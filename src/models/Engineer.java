package models;

import java.util.List;

public record Engineer(
        Long personnelId,
        String firstName,
        String lastName,
        String email,
        List<String> phones,
        Long teamId,
        String specialty,
        Long supervisorId
) implements Personnel {
    public Engineer {
        phones = List.copyOf(phones);
    }
}
