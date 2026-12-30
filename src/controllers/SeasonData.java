package controllers;

import java.util.*;
import models.*;
import services.*;

final class SeasonData {
    final List<Season> seasons=new ArrayList<>();
    Season season;
    History history;

    static SeasonData signed(ChampionshipSession session,Long selected) throws ServiceException {
        var d=new SeasonData();
        for(int year=History.LAST;year>=History.FIRST;year--)d.seasons.add(new Season((long)year,year));
        d.season=d.seasons.stream().filter(s->s.seasonId().equals(selected)).findFirst().orElse(d.seasons.getFirst());
        d.history=session.formulaOne().load(d.season.seasonYear());
        return d;
    }
}
