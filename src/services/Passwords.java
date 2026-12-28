package services;

import de.mkammerer.argon2.Argon2Factory;
import de.mkammerer.argon2.Argon2Factory.Argon2Types;
import models.ServiceException;
import java.util.Arrays;

final class Passwords {
    private Passwords() {}

    static String hash(char[] password) throws ServiceException {
        Checks.require(password != null && password.length >= 12 && password.length <= 256,
                "Use 12 to 256 characters for the password.");
        boolean nonSpace = false;
        for (char c : password) nonSpace |= !Character.isWhitespace(c);
        Checks.require(nonSpace, "A password cannot consist of spaces.");
        return Argon2Factory.create(Argon2Types.ARGON2id).hash(2, 19456, 1, password);
    }

    static boolean matches(String encoded, char[] password) {
        if (password == null || password.length == 0 || password.length > 256) return false;
        var hasher = Argon2Factory.create(Argon2Types.ARGON2id);
        if (encoded == null || !encoded.startsWith("$argon2id$")) {
            hasher.hash(2, 19456, 1, password);
            return false;
        }
        return hasher.verify(encoded, password);
    }

    static void clear(char[] password) {
        if (password != null) Arrays.fill(password, '\0');
    }
}
