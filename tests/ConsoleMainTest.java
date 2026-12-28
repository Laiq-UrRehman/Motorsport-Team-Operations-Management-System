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

    @Test void archiveShowsStandings() {
        String result = run("1\n2025\n1\n0\n0\n");
        assertTrue(result.contains("24 races"));
        assertTrue(result.contains("21 season drivers"));
        assertTrue(result.contains("Lando Norris"));
        assertTrue(result.contains("McLaren"));
        assertFalse(result.contains("Password >"));
    }

    @Test void demoCanInspectARaceAndReturnToTheGarage() {
        String result = run("1\n2025\n2\n18\ny\n3\n0\n0\n");
        assertTrue(result.contains("Singapore Grand Prix"));
        assertTrue(result.contains("George Russell"));
        assertTrue(result.contains("Milliseconds="));
        assertTrue(result.contains("MCL39"));
        assertTrue(result.contains("SF-25"));
        assertFalse(result.contains("CH-1-1"));
    }

    @Test void invalidChoicesAndCancelledFormsDoNotCloseTheApp() {
        String result = run("oops\n99\n1\n2025\n2\n:back\n1\n0\n0\n");
        assertTrue(result.contains("Enter a whole number."));
        assertTrue(result.contains("Choose a listed number."));
        assertTrue(result.contains("Cancelled."));
        assertTrue(result.contains("Lando Norris"));
    }

    @Test void endOfInputExitsCleanlyAndSettingsNeverPrintCredentials() {
        String result = run("4\n");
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
