package services;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import models.*;
import models.ChampionshipPoints;

import static org.junit.jupiter.api.Assertions.*;
import static models.ResultStatus.*;

class BackendTest {
    private final Race header = new Race(null, 1L, 1L, 1, "Opening round",
            Instant.parse("2026-04-12T12:00:00Z"), 50, 1, null, null);
    private final RaceParticipation winner = new RaceParticipation(null, 1L, 1L, 1, CLASSIFIED, 1, 50, 5000000L);

    @Test void scoresOnlyTopTenClassifiedDrivers() {
        int[] expected = {25, 18, 15, 12, 10, 8, 6, 4, 2, 1};
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], ChampionshipPoints.forResult(CLASSIFIED, i + 1));
        }
        assertEquals(0, ChampionshipPoints.forResult(CLASSIFIED, 11));
        assertEquals(0, ChampionshipPoints.forResult(CLASSIFIED, null));
        for (var status : List.of(PENDING, DNF, DSQ)) {
            assertEquals(0, ChampionshipPoints.forResult(status, 1));
        }
    }

    @Test void rejectsDuplicateKeysAndFinishingPositions() {
        for (var other : List.of(
                new RaceParticipation(null, 1L, 2L, 2, DNF, null, 10, null),
                new RaceParticipation(null, 2L, 1L, 2, DNF, null, 10, null),
                new RaceParticipation(null, 2L, 2L, 1, DNF, null, 10, null),
                new RaceParticipation(null, 2L, 2L, 2, CLASSIFIED, 1, 50, 5000001L))) {
            var sheet = new RaceSheet(header, List.of(winner, other));
            assertEquals(ErrorCode.DUPLICATE, assertThrows(ServiceException.class, () -> Races.validate(sheet)).code());
        }
    }

    @Test void validatesDraftStatusAndRaceLimits() {
        assertDoesNotThrow(() -> Races.validate(new RaceSheet(header, List.of(winner,
                new RaceParticipation(null, 2L, 2L, 2, PENDING, null, 0, null)))));
        for (var entry : List.of(
                new RaceParticipation(5L, 2L, 2L, 2, DNF, null, 20, null),
                new RaceParticipation(null, 2L, 2L, 2, PENDING, null, 1, null),
                new RaceParticipation(null, 2L, 2L, 2, DSQ, 2, 20, null),
                new RaceParticipation(null, 2L, 2L, 2, CLASSIFIED, null, 50, 1000L),
                new RaceParticipation(null, 2L, 2L, 2, CLASSIFIED, 2, 51, 1000L))) {
            var sheet = new RaceSheet(header, List.of(entry));
            assertEquals(ErrorCode.VALIDATION, assertThrows(ServiceException.class, () -> Races.validate(sheet)).code());
        }
    }

    @Test void passwordsUseFreshSaltsAndRejectUnprovisionedUsers() throws Exception {
        char[] password = UUID.randomUUID().toString().toCharArray();
        try {
            String encoded = Passwords.hash(password);
            assertTrue(encoded.startsWith("$argon2id$"));
            assertNotEquals(encoded, Passwords.hash(password));
            assertTrue(Passwords.matches(encoded, password));
            assertFalse(Passwords.matches(encoded, UUID.randomUUID().toString().toCharArray()));
            assertFalse(Passwords.matches(null, password));
            assertThrows(ServiceException.class, () -> Passwords.hash(new char[5]));
            assertThrows(ServiceException.class, () -> Passwords.hash(" ".repeat(16).toCharArray()));
        } finally {
            Passwords.clear(password);
        }
        assertArrayEquals(new char[password.length], password);
    }
}
