package services;

import java.time.Instant;
import java.util.Locale;
import models.ErrorCode;
import models.ServiceException;

final class Checks {
    private Checks() {}

    static void require(boolean condition, String message) throws ServiceException {
        if (!condition) throw new ServiceException(ErrorCode.VALIDATION, message);
    }

    static <T> T required(T value) throws ServiceException {
        require(value != null, "A required field is missing.");
        return value;
    }

    static long id(Long value) throws ServiceException {
        require(value != null && value > 0 && value < 1_000_000_000_000_000_000L, "Invalid identifier.");
        return value;
    }

    static String text(String value, int limit) throws ServiceException {
        require(value != null && !value.isBlank() && value.strip().length() <= limit,
                "Enter a nonblank value of at most " + limit + " characters.");
        return value.strip();
    }

    static String code(String value, int limit) throws ServiceException {
        return text(value, limit).toUpperCase(Locale.ROOT);
    }

    static String search(String query) throws ServiceException {
        require(query != null && query.length() <= 500, "Invalid search.");
        return "%" + query.strip().toLowerCase(Locale.ROOT)
                .replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
    }

    static Instant time(Instant value) throws ServiceException {
        require(value != null && value.compareTo(Instant.parse("0001-01-01T00:00:00Z")) >= 0
                && value.isBefore(Instant.parse("+10000-01-01T00:00:00Z")), "Invalid date and time.");
        return Instant.ofEpochMilli(value.toEpochMilli());
    }
}
