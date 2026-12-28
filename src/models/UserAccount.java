package models;

public record UserAccount(
        Long accountId,
        String username,
        Role roleCode,
        Long teamId,
        boolean enabled
) {}
