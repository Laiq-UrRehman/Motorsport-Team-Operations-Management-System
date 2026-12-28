import java.io.*;
import java.time.*;
import java.time.format.DateTimeParseException;
import java.util.*;
import models.*;

final class Terminal {
    private final Console console;
    private final BufferedReader input;
    private final PrintWriter output;

    Terminal() {
        console = System.console();
        input = console == null ? new BufferedReader(new InputStreamReader(System.in)) : null;
        output = console == null ? new PrintWriter(System.out, true) : console.writer();
    }

    Terminal(Reader reader, PrintWriter writer) {
        console = null;
        input = new BufferedReader(reader);
        output = writer;
    }

    void print(String text) {
        output.println(text);
        output.flush();
    }

    String line(String label) {
        output.print(label + " > ");
        output.flush();
        try {
            String answer = console == null ? input.readLine() : console.readLine();
            if (answer == null) throw new NoSuchElementException();
            if (answer.strip().equalsIgnoreCase(":back")) throw new Cancel();
            return answer.strip();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    char[] password(String label) {
        try {
            char[] value;
            if (console == null) {
                print("This input window may show passwords. Use a system terminal for hidden input.");
                output.print(label + " > ");
                output.flush();
                String answer = input.readLine();
                if (answer == null) throw new NoSuchElementException();
                value = answer.toCharArray();
            } else {
                value = console.readPassword("%s > ", label);
                if (value == null) throw new NoSuchElementException();
            }
            if (Arrays.equals(value, ":back".toCharArray())) throw new Cancel();
            return value;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    char[] newPassword() {
        char[] first = password("New password (12 to 256 characters)");
        try {
            char[] second = password("Repeat password");
            try {
                if (!Arrays.equals(first, second)) throw new IllegalArgumentException("Passwords differ.");
                return first.clone();
            } finally {
                Arrays.fill(second, '\0');
            }
        } finally {
            Arrays.fill(first, '\0');
        }
    }

    String text(String label) {
        String value = line(label);
        if (value.isEmpty()) throw new IllegalArgumentException("A value is required.");
        return value;
    }

    long id(String label) {
        long key = Long.parseLong(text(label));
        if (key <= 0) throw new IllegalArgumentException("IDs must be positive.");
        return key;
    }

    Long optionalId(String label) {
        String value = line(label);
        return value.isEmpty() ? null : Long.valueOf(value);
    }

    int number(String label) { return Integer.parseInt(text(label)); }

    Instant time(String label, boolean optional) {
        String value = line(label + " UTC (YYYY-MM-DD HH:mm or ISO 8601" + (optional ? ", blank for none" : "") + ")");
        if (optional && value.isEmpty()) return null;
        try {
            return Instant.parse(value);
        } catch (DateTimeParseException ignored) {
            try {
                return LocalDateTime.parse(value.replace(' ', 'T')).toInstant(ZoneOffset.UTC);
            } catch (DateTimeParseException invalid) {
                throw new IllegalArgumentException("Use a date and time such as 2026-05-14 13:00.");
            }
        }
    }

    boolean confirm(String label) {
        String answer = line(label + " [y/N]");
        return answer.equalsIgnoreCase("y") || answer.equalsIgnoreCase("yes");
    }

    @FunctionalInterface interface Action { void run() throws ServiceException; }
    record Option(String title, Action action) {}
    static Option option(String title, Action action) { return new Option(title, action); }
    private static class Cancel extends RuntimeException {}

    void menu(String title, String back, Option... options) throws ServiceException {
        while (choose(title, back, options)) {
        }
    }

    boolean choose(String title, String back, Option... options) throws ServiceException {
        List<Option> visible = Arrays.stream(options).filter(Objects::nonNull).toList();
        print("\n--- " + title + " ---");
        for (int i = 0; i < visible.size(); i++) print("  " + (i + 1) + "  " + visible.get(i).title());
        print("  0  " + back);
        try {
            String reply = line("Choice");
            if (reply.equals("0")) return false;
            int index = Integer.parseInt(reply) - 1;
            if (index < 0 || index >= visible.size()) throw new IllegalArgumentException("Choose a listed number.");
            visible.get(index).action().run();
        } catch (Cancel cancelled) {
            print("Cancelled.");
        } catch (NumberFormatException wrongType) {
            print("Enter a whole number.");
        } catch (IllegalArgumentException invalid) {
            print(invalid.getMessage());
        } catch (ServiceException failure) {
            if (failure.code() == ErrorCode.AUTHENTICATION) throw failure;
            print(failure.code() + " - " + failure.getMessage());
        }
        return true;
    }
}
