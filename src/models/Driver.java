package models;

import java.util.List;

public record Driver(
        Long personnelId,
        String firstName,
        String lastName,
        String email,
        List<String> phones,
        String licenceNo,
        int racingNumber
) implements Personnel {
    public Driver {
        phones = List.copyOf(phones);
    }
}
