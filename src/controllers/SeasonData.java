package controllers;

import services.History;
import java.io.*;
import java.util.*;
import models.*;
import services.ChampionshipSession;

final class SeasonData {
    List<Season> seasons;
    Season season;
    List<Team> teams;
    List<Circuit> circuits;
    List<Personnel> people;
    List<DriverRegistration> seats;
    List<Race> races;
    List<Car> cars;
    List<Component> parts = List.of();
    List<DriverStanding> drivers;
    List<TeamStanding> constructors;
    History history;
    long starts;

    String team(Long id) {
        return teams.stream().filter(t -> t.teamId().equals(id)).map(Team::teamName).findFirst().orElse("—");
    }
    String name(Long id) {
        return people.stream().filter(p -> p.personnelId().equals(id))
                .map(p -> p.firstName()+" "+p.lastName()).findFirst().orElse("—");
    }
    Circuit venue(Race r) {
        return circuits.stream().filter(c -> c.circuitId().equals(r.circuitId())).findFirst().orElseThrow();
    }
    Long owner(Long driver) {
        return seats.stream().filter(s -> s.driverId().equals(driver)).map(DriverRegistration::teamId)
                .findFirst().orElse(null);
    }
    private void choose(Long id) {
        season = seasons.stream().filter(s -> s.seasonId().equals(id)).findFirst()
                .orElse(seasons.isEmpty() ? null : seasons.getFirst());
    }

    static SeasonData live(ChampionshipSession s, Long selected) throws Exception {
        var d = new SeasonData();
        d.seasons = s.catalog().listSeasons();
        d.choose(selected);
        if (d.season == null) return d;
        long id = d.season.seasonId();
        d.teams = s.catalog().findTeams("");
        d.circuits = s.catalog().findCircuits("");
        d.people = s.roster().findPersonnel(id, "");
        d.seats = s.roster().listRegistrations(id);
        d.races = s.races().findRaces(id, "");
        d.cars = s.garage().findCars("");
        if (s.currentUser().roleCode() != Role.RACE_OFFICIAL) d.parts = s.garage().findComponents("");
        d.drivers = s.reports().driverStandings(id);
        d.constructors = s.reports().teamStandings(id);
        d.starts = s.reports().dashboard(id).visibleEntries();
        return d;
    }

    boolean hasF1;
    static SeasonData signed(ChampionshipSession session,Long selected,boolean f1,boolean available) throws Exception {
        if(!f1){
            var d=live(session,selected);
            d.hasF1=available;
            return d;
        }
        var d=years(selected);
        d.hasF1=true;
        d.history=session.formulaOne().load(d.season.seasonYear());
        return d;
    }
    static SeasonData archive(Long selected) throws IOException {
        var d=years(selected);
        d.history=new History(d.season.seasonYear());
        return d;
    }
    private static SeasonData years(Long selected) {
        var d = new SeasonData();
        d.seasons = new ArrayList<>();
        for (int year=History.LAST; year>=History.FIRST; year--) d.seasons.add(new Season((long)year,year));
        d.choose(selected);

        return d;
    }
}
