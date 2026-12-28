import javafx.collections.FXCollections;
import javafx.fxml.FXMLLoader;
import javafx.scene.control.TableView;
import org.junit.jupiter.api.Test;
import models.ErrorCode;
import models.ServiceException;
import models.*;
import services.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class ContractTest {
    @Test
    void aControllerCanBindDraftRowsWithoutOpeningADatabaseOrWindow() {
        var header = new Race(null, 2L, 3L, 1, "Harbour GP", Instant.EPOCH, 52, 1, null, null);
        var entry = new RaceParticipation(null, 4L, 7L, 1, ResultStatus.PENDING, null, 0, null);
        var rows = FXCollections.observableArrayList(entry);
        var sheet = new RaceSheet(header, rows);
        rows.clear();
        assertEquals(List.of(entry), sheet.entries());
        assertThrows(UnsupportedOperationException.class, () -> sheet.entries().clear());
        assertNotNull(FXMLLoader.class);
        assertNotNull(TableView.class);
    }

    @Test
    void personnelShareOneContractAndCopyTheirPhoneLists() {
        var phones = new ArrayList<>(List.of("+12025550123"));
        Personnel person = new Driver(5L, "Ada", "Ali", "ada@example.test", phones, "L01", 9);
        phones.clear();
        assertEquals(List.of("+12025550123"), person.phones());
        assertThrows(UnsupportedOperationException.class, () -> person.phones().clear());
        assertTrue(Personnel.class.isSealed());
        assertEquals(Set.of(Driver.class, Engineer.class, Mechanic.class),
                Set.of(Personnel.class.getPermittedSubclasses()));
    }

    @Test
    void accountProjectionOnlyContainsSafeFields() {
        var names = Arrays.stream(UserAccount.class.getRecordComponents())
                .map(field -> field.getName()).toList();
        assertEquals(List.of("accountId", "username", "roleCode", "teamId", "enabled"), names);
        assertEquals(Set.of("ADMIN", "TEAM_MANAGER", "RACE_OFFICIAL"),
                Arrays.stream(Role.values()).map(Enum::name).collect(Collectors.toSet()));
    }

    @Test
    void authenticationErrorsHaveAStableMachineReadableCode() {
        AuthService unavailable = (username, password) -> {
            throw new ServiceException(ErrorCode.AUTHENTICATION, "Sign in again");
        };
        var error = assertThrows(ServiceException.class,
                () -> unavailable.login("demo", new char[0]));
        assertEquals(ErrorCode.AUTHENTICATION, error.code());
        assertEquals("Sign in again", error.getMessage());
    }

    @Test
    void onlyLoginAndSessionExposeTheServiceBoundary() throws Exception {
        assertEquals(ChampionshipSession.class,
                AuthService.class.getMethod("login", String.class, char[].class).getReturnType());
        assertEquals(RaceSheet.class,
                RaceService.class.getMethod("saveRace", RaceSheet.class).getReturnType());
        for (Class<?> type : List.of(AuthService.class, AccountService.class, CatalogService.class,
                GarageService.class, RaceService.class, ReportService.class, RosterService.class)) {
            assertTrue(type.isInterface());
            for (var method : type.getDeclaredMethods()) {
                assertArrayEquals(new Class<?>[] { ServiceException.class }, method.getExceptionTypes());
            }
        }
    }
}
