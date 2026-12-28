# Pitwall | Motorsport Championship and Team Operations

Database Systems semester project · Laiq Ur Rehman · Member 1

This repository contains the database design, Java backend and console application. You can explore 2012–2026 Formula 1 seasons offline or sign in to manage a separate league in Oracle. Editing league records leaves the historical archive unchanged.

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

Member 2 supplies the Oracle installation and MongoDB setup scripts separately. Use a prepared project schema for live mode. Set these environment variables before launching the console. Keep credentials outside the repository.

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

Extract the other members’ packages into the project root, preserving their paths. Member 3 supplies the JavaFX interface. Maven builds the desktop JAR automatically when `src/GUIMain.java` is present.

## Data credits

The season files adapt [F1DB](https://github.com/f1db/f1db/releases/tag/v2026.23.0) under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). The Python importer selects and reorganizes the source data for the console. Weather and tyre data include OpenF1 and FastF1 extracts via Kaggle contributors akashrane2609 and quantumkaze. The archive also includes simulated operational records for coursework.
