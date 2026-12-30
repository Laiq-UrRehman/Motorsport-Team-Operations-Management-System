import java.io.PrintWriter;
import java.io.StringReader;
import java.io.StringWriter;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ConsoleMainTest {
    private String run(String commands) {
        StringWriter output = new StringWriter();
        new ConsoleMain(new Terminal(new StringReader(commands), new PrintWriter(output))).run();
        return output.toString();
    }

    @Test void startMenuRequiresSignIn() {
        var result=run("oops\n99\n0\n");
        assertTrue(result.contains("Sign in"));
        assertTrue(result.contains("Enter a whole number."));
        assertTrue(result.contains("Choose a listed number."));
        assertFalse(result.contains("offline"));
    }

    @Test void endOfInputExitsCleanlyAndSettingsNeverPrintCredentials() {
        String result = run("3\n");
        assertTrue(result.contains("Input closed."));
        assertTrue(result.matches("(?s).*ORACLE_PASSWORD  (set|missing)\\R.*"));
        assertTrue(result.matches("(?s).*MONGODB_URI  (set|missing)\\R.*"));
    }

    @Test void acceptsUtcTimestampsWithoutDependingOnLocalTimeZone() {
        var ui = new Terminal(new StringReader("2026-03-08 13:00\n2026-03-08T18:00:00+05:00\n\n"),
                new PrintWriter(new StringWriter()));
        Instant expected = Instant.parse("2026-03-08T13:00:00Z");
        assertEquals(expected, ui.time("Start", false));
        assertEquals(expected, ui.time("Start", false));
        assertNull(ui.time("Removed", true));
    }
}
