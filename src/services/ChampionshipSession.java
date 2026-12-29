package services;

import models.UserAccount;

public interface ChampionshipSession extends AutoCloseable {
    UserAccount currentUser();

    CatalogService catalog();

    RosterService roster();

    RaceService races();

    GarageService garage();

    AccountService accounts();
    FormulaOne formulaOne();

    ReportService reports();

    @Override
    void close();
}
