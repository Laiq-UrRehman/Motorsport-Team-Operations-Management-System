package services;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.function.Executable;
import models.*;
import java.time.Instant;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static models.ErrorCode.*;
import static models.Role.*;
import static models.ResultStatus.*;

@EnabledIfEnvironmentVariable(named = "MC_INTEGRATION_TESTS", matches = "true")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class BackendIntegrationTest {
    private MotorsportBackend backend;
    private ChampionshipSession admin;
    private ChampionshipSession manager;
    private ChampionshipSession official;
    private final String suffix = UUID.randomUUID().toString().substring(0, 8);
    private final String password = UUID.randomUUID().toString();
    private final Instant start = Instant.parse("2026-10-12T12:00:00Z");

    private static void expect(ErrorCode code, Executable operation) {
        assertEquals(code, assertThrows(ServiceException.class, operation).code());
    }

    private UserAccount create(String username, Role role, Long team) throws ServiceException {
        return admin.accounts().createAccount(new UserAccount(null, username, role, team, true),
                password.toCharArray());
    }

    @BeforeAll void startBackend() throws Exception {
        backend = new MotorsportBackend();
        String secret = Objects.requireNonNull(System.getenv("MC_TEST_ADMIN_PASSWORD"));
        try {
            admin = backend.login("league.admin", secret.toCharArray());
        } catch (ServiceException failure) {
            if (failure.code() != AUTHENTICATION) throw failure;
            backend.initializeAdmin(secret.toCharArray());
            admin = backend.login("league.admin", secret.toCharArray());
        }
        create("manager." + suffix, TEAM_MANAGER, 1L);
        create("official." + suffix, RACE_OFFICIAL, null);
        manager = backend.login("manager." + suffix, password.toCharArray());
        official = backend.login("official." + suffix, password.toCharArray());
    }

    @AfterAll void stopBackend() {
        if (manager != null) manager.close();
        if (official != null) official.close();
        if (admin != null) admin.close();
        if (backend != null) backend.close();
    }

    @Test void seededReportsAndLiveRefresh() throws Exception {
        assertEquals(30, admin.reports().driverStandings(15).size());
        assertEquals(15, official.reports().teamStandings(15).size());
        assertEquals(1, manager.reports().teamStandings(15).size());
        assertEquals(2, manager.reports().driverStandings(15).size());
        assertEquals(2, manager.races().loadRace(57).entries().size());
        assertEquals(30, admin.races().loadRace(57).entries().size());
        assertTrue(manager.reports().dashboard(15).visibleEntries() < admin.reports().dashboard(15).visibleEntries());
        expect(FORBIDDEN, () -> manager.reports().refreshAnalytics());
        Instant refreshed = admin.reports().refreshAnalytics();
        List<PitPerformance> pits = manager.reports().pitPerformance(15);
        assertEquals(1, pits.size());
        assertEquals(1L, pits.getFirst().teamId());
        assertEquals(refreshed, pits.getFirst().refreshedAt());
        assertEquals(15, official.reports().pitPerformance(15).size());
        assertEquals(6, pits.getFirst().stopCount());
        assertEquals("14095.50", pits.getFirst().averageMs().toPlainString());
    }

    @Test void passwordAndAccountChangesRevokeOldSessions() throws Exception {
        UserAccount account = create("staff." + suffix, TEAM_MANAGER, 2L);
        long id = account.accountId();
        char[] original = password.toCharArray();
        try (var old = backend.login(account.username(), original)) {
            assertArrayEquals(new char[original.length], original);
            assertEquals(2L, old.catalog().findTeams("").getFirst().teamId());
            admin.accounts().setEnabled(id, false);
            expect(AUTHENTICATION, () -> backend.login(account.username(), password.toCharArray()));
            admin.accounts().setEnabled(id, true);
            expect(AUTHENTICATION, () -> old.catalog().listSeasons());
            expect(AUTHENTICATION, () -> old.garage().deleteCar(2));
        }
        String replacement = UUID.randomUUID().toString();
        try (var old = backend.login(account.username(), password.toCharArray())) {
            admin.accounts().resetPassword(id, replacement.toCharArray());
            expect(AUTHENTICATION, () -> old.catalog().listSeasons());
            expect(AUTHENTICATION, () -> backend.login(account.username(), password.toCharArray()));
        }
        CatalogService handle;
        try (var updated = backend.login(account.username(), replacement.toCharArray())) {
            handle = updated.catalog();
        }
        expect(AUTHENTICATION, handle::listSeasons);
        expect(FORBIDDEN, () -> manager.accounts().listAccounts());
        expect(VALIDATION, () -> admin.accounts().setEnabled(admin.currentUser().accountId(), false));
    }

    @Test void teamScopeAppliesToSearchAndDirectIds() throws Exception {
        assertEquals(1, manager.catalog().findTeams("").size());
        assertTrue(manager.catalog().findTeams("%").isEmpty());
        assertTrue(manager.garage().findCars("").stream().allMatch(car -> car.teamId() == 1L));
        assertTrue(manager.roster().listRegistrations(15).stream().allMatch(reg -> reg.teamId() == 1L));
        assertTrue(official.roster().findPersonnel(15, "").stream().allMatch(Driver.class::isInstance));
        expect(NOT_FOUND, () -> manager.races().listPitStops(57, 2));
        expect(NOT_FOUND, () -> manager.races().listPenalties(57, 2));
        expect(NOT_FOUND, () -> manager.garage().saveCar(new Car(2L, 1L, "WRONG", "Foreign")));
        expect(NOT_FOUND, () -> manager.garage().listMaintenance(2));
        expect(FORBIDDEN, () -> official.garage().findComponents(""));
        expect(FORBIDDEN, () -> admin.races().approveResults(60, 1));
        expect(FORBIDDEN, () -> manager.races().deleteRace(60, 1));
    }

    @Test void catalogAndStaffChanges() throws Exception {
        CatalogService catalog = admin.catalog();
        Team team = catalog.saveTeam(new Team(null, suffix, "Test team", "Pakistan"));
        assertEquals(List.of(team), catalog.findTeams(suffix));
        catalog.deleteTeam(team.teamId());
        Circuit circuit = catalog.saveCircuit(new Circuit(null, suffix, "Track", "Lahore", "Pakistan", 4400));
        assertEquals(List.of(circuit), catalog.findCircuits(suffix));
        catalog.deleteCircuit(circuit.circuitId());

        RosterService roster = manager.roster();
        String email = suffix + "@example.org";
        Personnel engineer = roster.savePersonnel(new Engineer(null, "Ali", "Iqbal", email,
                List.of("+923001234567", "+923001234568"), 1L, "Telemetry", 101L));
        assertEquals(2, engineer.phones().size());
        assertEquals(List.of(engineer), roster.findPersonnel(15, suffix));
        Long key = engineer.personnelId();
        expect(NOT_FOUND, () -> roster.savePersonnel(new Engineer(key, "Ali", "Iqbal", email,
                List.of(), 1L, "Telemetry", 102L)));
        assertEquals(List.of(engineer), roster.findPersonnel(15, suffix));
        Personnel updated = roster.savePersonnel(new Engineer(key, "Ali", "Iqbal", email,
                List.of("+923001234569"), 1L, "Data", null));
        assertEquals(List.of(updated), roster.findPersonnel(15, suffix));
        roster.deletePersonnel(key);
        assertTrue(roster.findPersonnel(15, suffix).isEmpty());
    }

    @Test void garageEnforcesOwnershipAndFitmentDates() throws Exception {
        GarageService garage = manager.garage();
        Long car = garage.saveCar(new Car(null, 1L, "CH-" + suffix, "Test")).carId();
        Long part = garage.saveComponent(new Component(null, 1L, "PT-" + suffix, "Wing")).componentId();
        var open = garage.saveInstallation(new ComponentInstallation(null, part, car, start, null));
        expect(CONFLICT, () -> garage.saveInstallation(
                new ComponentInstallation(null, part, car, start.plusSeconds(10), start.plusSeconds(60))));
        var closed = garage.saveInstallation(
                new ComponentInstallation(open.installationId(), part, car, start, start.plusSeconds(30)));
        assertEquals(List.of(closed), garage.listInstallations(car));
        expect(NOT_FOUND, () -> garage.saveMaintenance(new MaintenanceRecord(null, car, 202L, start, "Test")));
        var job = garage.saveMaintenance(new MaintenanceRecord(null, car, 201L, start, "Checked brakes"));
        assertEquals(List.of(job), garage.listMaintenance(car));
        expect(REFERENCED, () -> garage.deleteCar(car));
        garage.deleteMaintenance(job.maintenanceId());
        garage.deleteInstallation(open.installationId());
        garage.deleteComponent(part);
        garage.deleteCar(car);
    }

    private static RaceParticipation entry(Long race, long driver, long car, int position) {
        return new RaceParticipation(race, driver, car, position, CLASSIFIED, position, 20, 1800000L + position);
    }

    @Test void shorteningAFullDraftChecksTheFinalLapCounts() throws Exception {
        RaceService races = admin.races();
        Race header = new Race(null, 15L, 1L, 99, "Test", start, 20, 1, null, null);
        Race original = races.saveRace(new RaceSheet(header, List.of(entry(null, 1, 1, 1)))).race();
        Long key = original.raceId();
        Race shorter = new Race(key, 15L, 1L, 99, "Test", start, 15, original.revision(), null, null);
        RaceParticipation revised = new RaceParticipation(key, 1L, 1L, 1, CLASSIFIED, 1, 15, 1350000L);
        RaceSheet saved = races.saveRace(new RaceSheet(shorter, List.of(revised)));
        assertEquals(15, saved.race().scheduledLaps());
        assertEquals(List.of(revised), saved.entries());
        races.deleteRace(key, saved.race().revision());
        expect(NOT_FOUND, () -> races.loadRace(key));
    }

    @Test void raceChangesRollBackAndApprovalLocksTheResults() throws Exception {
        int year = admin.catalog().listSeasons().getFirst().seasonYear() + 1;
        long season = admin.catalog().saveSeason(new Season(null, year)).seasonId();
        admin.roster().saveRegistration(new DriverRegistration(season, 1L, 1L, 1));
        admin.roster().saveRegistration(new DriverRegistration(season, 16L, 1L, 2));
        Instant at = Instant.parse(year + "-05-14T11:00:00Z");
        Race header = new Race(null, season, 1L, 1, "Round one", at, 20, 1, null, null);
        RaceService races = official.races();
        expect(NOT_FOUND, () -> races.saveRace(new RaceSheet(header, List.of(
                entry(null, 1, 1, 1), entry(null, 16, 99999, 2)))));
        assertTrue(races.findRaces(season, "").isEmpty());
        RaceSheet initial = races.saveRace(new RaceSheet(header, List.of(
                entry(null, 1, 1, 1), entry(null, 16, 16, 2))));
        Long key = initial.race().raceId();
        expect(VALIDATION, () -> races.saveRace(new RaceSheet(initial.race(), List.of(
                entry(key, 1, 16, 2), entry(key, 16, 2, 1)))));
        assertEquals(initial, races.loadRace(key));
        RaceSheet swapped = races.saveRace(new RaceSheet(initial.race(), List.of(
                entry(key, 1, 16, 2), entry(key, 16, 1, 1))));
        assertEquals(16L, swapped.entries().getFirst().driverId());
        expect(CONFLICT, () -> races.saveRace(initial));
        PitStop stop = new PitStop(key, 1L, 1, 10, at.plusSeconds(900), 12500);
        manager.races().savePitStop(stop, swapped.race().revision());
        assertEquals(List.of(stop), races.listPitStops(key, 1));
        Race draft = races.loadRace(key).race();
        expect(REFERENCED, () -> races.deleteRace(key, draft.revision()));
        assertEquals(draft, races.loadRace(key).race());
        Penalty sanction = new Penalty(null, key, 1L, at.plusSeconds(1100), "Track limits", 5);
        expect(FORBIDDEN, () -> admin.races().savePenalty(sanction, draft.revision()));
        Penalty saved = races.savePenalty(sanction, draft.revision());
        assertEquals(List.of(saved), races.listPenalties(key, 1));
        expect(CONFLICT, () -> races.approveResults(key, draft.revision()));
        assertTrue(admin.reports().teamStandings(season).isEmpty());
        Race approved = races.approveResults(key, races.loadRace(key).race().revision()).race();
        assertEquals(official.currentUser().accountId(), approved.approvedBy());
        assertNotNull(approved.approvedAt());
        assertEquals(43, admin.reports().teamStandings(season).getFirst().points());
        expect(CONFLICT, () -> races.deletePenalty(saved.penaltyId(), approved.revision()));
        expect(CONFLICT, () -> races.deleteRace(key, approved.revision()));
    }
}
