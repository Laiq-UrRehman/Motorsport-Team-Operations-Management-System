# Pitwall | Motorsport Championship and Team Operations

Database Systems semester project

Pitwall combines a JavaFX dashboard, a Java console, Oracle league management and MongoDB pit reports. The bundled 2012–2026 archive also works offline.

## Upgrade an existing Oracle league

1. Close Pitwall and back up your database. Run [11_f1.sql](database/oracle/11_f1.sql) with F5 in SQL Developer as the Motorsport schema owner. Leave the original installation and seed scripts alone.
2. Run `src/GUIMain.java` and sign in with the existing administrator account. The first admin sign-in imports the seasons into an empty F1_SEASON table. Leave initialization unchecked.
3. Open **Pit analysis** and select **Refresh from Oracle**. This updates all F1 seasons in MongoDB.
4. Check for 15 rows in F1_SEASON, 314 in F1_RACE, 6,512 in F1_ENTRY and 11,832 in F1_STOP before making edits.

## Data retention

Keep the season JSON files, operational records, accounts and backups. The migration preserves the original league and creates PRE_F1_ copies in the same schema. Protect these copies like the live database because they include account hashes. The original season payload remains available alongside each edited season.

Use **Switch to league** for account management and the full league operations. The fictional league data, its MongoDB snapshots and the offline demo are candidates for later removal only after the migration has been verified and the remaining operations have been ported. The upgrade deletes none of them.

## Run the console

Use JDK 21 or later and Maven 3.9. From the folder containing `pom.xml`, run

```sh
mvn clean verify
java -jar target/motorsport-console.jar
```

In VS Code, open the project folder, let the Java extension import Maven dependencies and select **Run Java** in `src/ConsoleMain.java`.

Choose **1** to browse the archive without a database. Choose **4** to check which connection settings are present.

## Project files

| Path | Contents |
| --- | --- |
| [Championship.drawio](database/Championship.drawio) | Entity relationships and database design |
| `src/models/` | League records, roles and scoring rules |
| `src/services/` | Authentication, race approval, team operations and reports |
| `src/database/` | Oracle JDBC access and MongoDB snapshot queries |
| `resources/` | Season archives, weather and tyre data |
| `tests/` | Console and backend tests |

## Live mode

The Oracle and MongoDB setup scripts are under `database/`. Use a prepared project schema for live mode. Set these environment variables before launching the console. Keep credentials outside the repository.

| Variable | Local example or value |
| --- | --- |
| `ORACLE_JDBC_URL` | `jdbc:oracle:thin:@//localhost:1521/FREEPDB1` |
| `ORACLE_USER` | `motorsport` |
| `ORACLE_PASSWORD` | Your Oracle schema password |
| `MONGODB_URI` | `mongodb://localhost:27017` for pit reports |
| `MONGODB_DATABASE` | `motorsport` by default |

Choose **3** once on a fresh installation to initialize `league.admin`. Choose **2** for subsequent sign-ins using your application credentials. MongoDB reports use the latest published snapshot of Oracle data.

**Testing:** Leave `MC_INTEGRATION_TESTS` unset unless you have disposable seeded databases. Enabling these tests commits changes to accounts and races.

## Team integration

Maven builds the JavaFX interface and backend together. Run `java -jar target/motorsport-desktop.jar` after packaging.

## Data credits

The season files adapt [F1DB](https://github.com/f1db/f1db/releases/tag/v2026.23.0) under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). The Python importer selects and reorganizes the source data for the console. Weather and tyre data include OpenF1 and FastF1 extracts via Kaggle contributors akashrane2609 and quantumkaze. The archive also includes simulated operational records for coursework.
