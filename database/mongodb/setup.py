import argparse
from collections import defaultdict
from datetime import datetime, timezone
import json
import os
from pathlib import Path
from pprint import pprint

from bson import Int64, ObjectId, Decimal128
from pymongo import MongoClient


def shape(fields):
    return dict(bsonType="object", required=list(fields), properties=fields, additionalProperties=False)


def array_of(fields):
    return dict(bsonType="array", items=shape(fields))


def schema(db):
    text = {"bsonType": "string", "minLength": 1}
    id = {"bsonType": "long", "minimum": 1}
    optionalId = {"bsonType": ["long", "null"], "minimum": 1}
    positive = {"bsonType": "int", "minimum": 1}
    date = {"bsonType": "date"}
    optionalDate = {"bsonType": ["date", "null"]}
    stops = array_of({"stopNo": positive, "lapNo": positive, "stoppedAt": date, "durationMs": positive})
    penalties = array_of({"penaltyId": id, "issuedAt": date, "reason": text, "secondsAdded": positive})
    entries = array_of(
        {
            "driverId": id,
            "teamId": id,
            "carId": id,
            "gridPosition": positive,
            "resultStatus": {"enum": ["PENDING", "CLASSIFIED", "DNF", "DSQ"]},
            "finishPosition": {"bsonType": ["int", "null"], "minimum": 1},
            "lapsCompleted": {"bsonType": "int", "minimum": 0},
            "elapsedMs": optionalId,
            "stops": stops,
            "penalties": penalties,
        }
    )
    entries["items"]["oneOf"] = [
        {"properties": {"resultStatus": {"enum": ["CLASSIFIED"]}, "finishPosition": positive}},
        {
            "properties": {
                "resultStatus": {"enum": ["PENDING", "DNF", "DSQ"]},
                "finishPosition": {"bsonType": "null"},
            }
        },
    ]

    registrations = array_of({"seasonId": id, "teamId": id, "activeSeat": {"enum": [1, 2, None]}})
    variants = {
        "DRIVER": {"licenceNo": text, "racingNumber": positive, "registrations": registrations},
        "ENGINEER": {"teamId": id, "specialty": text, "supervisorId": optionalId},
        "MECHANIC": {"teamId": id, "qualification": text},
    }
    fields = {
        "seasons": {"seasonId": id, "seasonYear": positive},
        "circuits": {
            "circuitId": id,
            "circuitCode": text,
            "circuitName": text,
            "city": text,
            "country": text,
            "lengthM": positive,
        },
        "teams": {"teamId": id, "teamCode": text, "teamName": text, "country": text},
        "accounts": {
            "accountId": id,
            "username": text,
            "roleCode": {"enum": ["ADMIN", "TEAM_MANAGER", "RACE_OFFICIAL"]},
            "teamId": optionalId,
            "enabled": {"bsonType": "bool"},
        },
        "personnel": {
            "personnelId": id,
            "firstName": text,
            "lastName": text,
            "email": text,
            "phones": {"bsonType": "array", "uniqueItems": True, "items": text},
            "kind": text,
            "details": {"bsonType": "object"},
        },
        "cars": {"carId": id, "teamId": id, "chassisNo": text, "modelName": text},
        "components": {"componentId": id, "teamId": id, "serialNo": text, "partType": text},
        "installations": {
            "installationId": id,
            "componentId": id,
            "carId": id,
            "installedAt": date,
            "removedAt": optionalDate,
        },
        "maintenance": {
            "maintenanceId": id,
            "carId": id,
            "mechanicId": id,
            "performedAt": date,
            "workSummary": text,
        },
        "races": {
            "raceId": id,
            "seasonId": id,
            "circuitId": id,
            "roundNo": positive,
            "raceName": text,
            "startsAt": date,
            "scheduledLaps": positive,
            "revision": positive,
            "approvedBy": optionalId,
            "approvedAt": optionalDate,
            "entries": entries,
        },
    }

    existing = db.list_collection_names()
    for name, body in fields.items():
        spec = shape({"_id": {"bsonType": "objectId"}, "snapshotId": text, **body})
        if name == "personnel":
            spec["oneOf"] = [
                {"properties": {"kind": {"enum": [kind]}, "details": shape(detail)}}
                for kind, detail in variants.items()
            ]
        validator = {"$jsonSchema": spec}
        if name in existing:
            db.command(
                "collMod", name, validator=validator, validationLevel="strict", validationAction="error"
            )
        else:
            db.create_collection(name, validator=validator)
        db[name].create_index([("snapshotId", 1), (next(iter(body)), 1)], unique=True)
    if "snapshot_state" not in existing:
        db.create_collection(
            "snapshot_state",
            validator={
                "$jsonSchema": shape(
                    {"_id": {"enum": ["current"]}, "snapshotId": text, "refreshedAt": date}
                )
            },
        )
    db.races.create_index([("snapshotId", 1), ("seasonId", 1), ("startsAt", 1)])
    db.maintenance.create_index(
        [("snapshotId", 1), ("carId", 1), ("performedAt", -1)], name="job_car_time"
    )


def check(ok, message):
    if not ok:
        raise ValueError(message)


def read_export(path):
    tables = defaultdict(list)
    with path.open(encoding="utf-8-sig") as stream:
        for line in stream:
            if not line.strip():
                continue
            row = json.loads(line)
            table = row.pop("type")
            if not table.startswith("Q"):
                for key, value in row.items():
                    if value is None:
                        continue
                    if key.endswith("Id") or key in ("approvedBy", "elapsedMs"):
                        row[key] = Int64(value)
                    elif key.endswith("At"):
                        row[key] = datetime.fromisoformat(value.replace("Z", "+00:00"))
            tables[table].append(row)
    return tables


TABLES = dict(
    seasons="SEASON",
    circuits="CIRCUIT",
    teams="TEAM",
    accounts="USER_ACCOUNT",
    personnel="PERSONNEL",
    cars="CAR",
    components="COMPONENT",
    installations="COMPONENT_INSTALLATION",
    maintenance="MAINTENANCE_RECORD",
    races="RACE",
)


def prepare(t):
    def index(table, key):
        rows = {r[key]: r for r in t[table]}
        check(len(rows) == len(t[table]), "Duplicate " + key)
        return rows

    teams = index("TEAM", "teamId")
    seasons = index("SEASON", "seasonId")
    circuits = index("CIRCUIT", "circuitId")
    people = index("PERSONNEL", "personnelId")
    cars = index("CAR", "carId")
    parts = index("COMPONENT", "componentId")
    accounts = index("USER_ACCOUNT", "accountId")
    races = index("RACE", "raceId")
    for p in people.values():
        p["phones"] = []
    for phone in t["PERSONNEL_PHONE"]:
        people[phone["personnelId"]]["phones"].append(phone["phoneNumber"])
    for kind in ("DRIVER", "ENGINEER", "MECHANIC"):
        for details in t[kind]:
            person = people[details.pop("personnelId")]
            check("kind" not in person, "Overlapping staff subtype")
            person.update(kind=kind, details=details)
            if kind == "DRIVER":
                details["registrations"] = []
            else:
                check(details["teamId"] in teams, "Unknown employer")
    for p in people.values():
        d = p["details"]
        if d.get("supervisorId"):
            lead = people[d["supervisorId"]]
            check(
                lead["kind"] == "ENGINEER" and lead["details"]["teamId"] == d["teamId"], "Invalid lead"
            )
    registered = {}
    for r in t["DRIVER_REGISTRATION"]:
        driver = r.pop("driverId")
        key = r["seasonId"], driver
        check(
            key not in registered and r["teamId"] in teams and r["seasonId"] in seasons,
            "Invalid registration",
        )
        people[driver]["details"]["registrations"].append(r)
        registered[key] = r["teamId"]
    for a in accounts.values():
        check(
            a["teamId"] in teams if a["roleCode"] == "TEAM_MANAGER" else a["teamId"] is None,
            "Invalid account scope",
        )
        a["enabled"] = a["enabled"] == 1
    for asset in [*cars.values(), *parts.values()]:
        check(asset["teamId"] in teams, "Unknown asset owner")
    for item in t["COMPONENT_INSTALLATION"]:
        check(
            cars[item["carId"]]["teamId"] == parts[item["componentId"]]["teamId"], "Invalid installation"
        )
    for job in t["MAINTENANCE_RECORD"]:
        m = people[job["mechanicId"]]
        check(
            m["kind"] == "MECHANIC" and m["details"]["teamId"] == cars[job["carId"]]["teamId"],
            "Invalid assignment",
        )
    for r in races.values():
        check(r["seasonId"] in seasons and r["circuitId"] in circuits, "Invalid event")
        check(
            (
                r["approvedBy"] is None
                if r["approvedAt"] is None
                else accounts[r["approvedBy"]]["roleCode"] == "RACE_OFFICIAL"
            ),
            "Invalid certification",
        )
        r["entries"] = []
    entries = {}
    for e in t["RACE_PARTICIPATION"]:
        race_id = e.pop("raceId")
        race = races[race_id]
        key = race_id, e["driverId"]
        team = registered[race["seasonId"], e["driverId"]]
        check(key not in entries and cars[e["carId"]]["teamId"] == team, "Invalid grid entry")
        e.update(teamId=team, stops=[], penalties=[])
        race["entries"].append(e)
        entries[key] = e
    for table, field in (("PIT_STOP", "stops"), ("PENALTY", "penalties")):
        for item in t[table]:
            entries[item.pop("raceId"), item.pop("driverId")][field].append(item)
    for race in races.values():
        race["entries"].sort(key=lambda e: e["gridPosition"])
    check(len(t["TOTALS"]) == 1, "Incomplete export")


def publish(db, t):
    prepare(t)
    snapshotId = str(ObjectId())
    batch = {"snapshotId": snapshotId}
    check(set(TABLES).union({"snapshot_state"}) <= set(db.list_collection_names()), "Run schema first")
    try:
        for name, table in TABLES.items():
            docs = [dict(row, **batch) for row in t[table]]
            if docs:
                db[name].insert_many(docs)
            check(db[name].count_documents(batch) == len(docs), "Count mismatch in " + name)
        totals = next(
            db.races.aggregate(
                [
                    {"$match": {"snapshotId": snapshotId, "approvedAt": {"$ne": None}}},
                    {"$unwind": "$entries"},
                    {
                        "$group": {
                            "_id": None,
                            "entries": {"$sum": 1},
                            "points": {
                                "$sum": {
                                    "$cond": [
                                        {
                                            "$and": [
                                                {"$eq": ["$entries.resultStatus", "CLASSIFIED"]},
                                                {"$lte": ["$entries.finishPosition", 10]},
                                            ]
                                        },
                                        {
                                            "$arrayElemAt": [
                                                [0, 25, 18, 15, 12, 10, 8, 6, 4, 2, 1],
                                                "$entries.finishPosition",
                                            ]
                                        },
                                        0,
                                    ]
                                }
                            },
                        }
                    },
                ]
            ),
            dict(entries=0, points=0),
        )
        check(
            all(totals[k] == t["TOTALS"][0][k] for k in ("entries", "points")), "Oracle totals mismatch"
        )
    except Exception:
        for name in TABLES:
            db[name].delete_many(batch)
        raise
    db.snapshot_state.replace_one(
        {"_id": "current"},
        dict(_id="current", **batch, refreshedAt=datetime.now(timezone.utc)),
        upsert=True,
    )
    print("Published", snapshotId, totals)


def reports(db, t):
    current = db.snapshot_state.find_one({"_id": "current"})
    check(current, "No published snapshot")
    snapshotId = current["snapshotId"]

    def compare(code, rows):
        actual = list(rows)
        check(t[code] and len(t[code]) == len(actual), code + " count mismatch")
        for expected, row in zip(t[code], actual):
            for key, value in expected.items():
                result = row[key]
                if isinstance(result, Decimal128):
                    result = float(result.to_decimal())
                check(str(result) == str(value) or result == value, f"{code} mismatch in {key}")
        print("PASS", code, len(actual), "Oracle rows")

    trial = "trial-" + str(ObjectId())
    try:
        job = db.maintenance.insert_one(
            dict(
                snapshotId=trial,
                maintenanceId=Int64(9001),
                carId=Int64(1),
                mechanicId=Int64(201),
                performedAt=datetime(2026, 2, 10, 9, tzinfo=timezone.utc),
                workSummary="Inspect brakes",
            )
        )
        change = db.maintenance.update_one(
            dict(_id=job.inserted_id, snapshotId=trial), {"$set": {"workSummary": "Replace brake pads"}}
        )
        check(change.modified_count == 1, "Trial update failed")
    finally:
        db.maintenance.delete_many(dict(snapshotId=trial))
    pprint(
        list(
            db.races.find(
                dict(
                    snapshotId=snapshotId,
                    seasonId=15,
                    startsAt={"$gte": datetime(2026, 4, 1), "$lt": datetime(2027, 1, 1)},
                ),
                dict(_id=0, raceId=1, raceName=1, startsAt=1),
            )
            .sort("startsAt")
            .limit(3)
        )
    )
    seat = dict(seasonId=15, teamId=1, activeSeat={"$in": [1, 2]})
    pprint(
        list(
            db.personnel.find(
                {
                    "snapshotId": snapshotId,
                    "kind": "DRIVER",
                    "details.registrations": {"$elemMatch": seat},
                },
                {
                    "_id": 0,
                    "personnelId": 1,
                    "seats": {
                        "$filter": {
                            "input": "$details.registrations",
                            "as": "r",
                            "cond": {
                                "$and": [
                                    {"$eq": ["$$r.seasonId", 15]},
                                    {"$eq": ["$$r.teamId", 1]},
                                    {"$in": ["$$r.activeSeat", [1, 2]]},
                                ]
                            },
                        }
                    },
                },
            )
            .sort("personnelId")
            .limit(2)
        )
    )
    jobs = dict(snapshotId=snapshotId, carId=1)
    pprint(
        list(
            db.maintenance.find(jobs, dict(_id=0, maintenanceId=1, performedAt=1, workSummary=1))
            .sort("performedAt", -1)
            .limit(5)
        )
    )
    compare(
        "Q07",
        db.races.aggregate(
            [
                {"$match": {"snapshotId": snapshotId, "raceId": Int64(57)}},
                {"$unwind": "$entries"},
                {
                    "$lookup": {
                        "from": "cars",
                        "localField": "entries.carId",
                        "foreignField": "carId",
                        "pipeline": [{"$match": {"snapshotId": snapshotId}}],
                        "as": "car",
                    }
                },
                {"$unwind": "$car"},
                {
                    "$project": {
                        "_id": 0,
                        "driverId": "$entries.driverId",
                        "teamId": "$entries.teamId",
                        "chassisNo": "$car.chassisNo",
                    }
                },
                {"$sort": {"driverId": 1}},
            ]
        ),
    )
    compare(
        "Q08",
        db.cars.aggregate(
            [
                {"$match": {"snapshotId": snapshotId}},
                {
                    "$lookup": {
                        "from": "maintenance",
                        "localField": "carId",
                        "foreignField": "carId",
                        "pipeline": [{"$match": {"snapshotId": snapshotId}}],
                        "as": "jobs",
                    }
                },
                {"$project": {"_id": 0, "carId": 1, "jobs": {"$size": "$jobs"}}},
                {"$sort": {"carId": 1}},
            ]
        ),
    )
    compare(
        "Q06",
        db.races.aggregate(
            [
                {
                    "$match": {
                        "snapshotId": snapshotId,
                        "seasonId": Int64(15),
                        "approvedAt": {"$ne": None},
                    }
                },
                {"$unwind": "$entries"},
                {"$unwind": "$entries.stops"},
                {
                    "$group": {
                        "_id": "$entries.teamId",
                        "stopCount": {"$sum": 1},
                        "averageMs": {"$avg": {"$toDecimal": "$entries.stops.durationMs"}},
                        "fastestMs": {"$min": "$entries.stops.durationMs"},
                    }
                },
                {"$match": {"stopCount": {"$gte": 3}}},
                {
                    "$lookup": {
                        "from": "teams",
                        "localField": "_id",
                        "foreignField": "teamId",
                        "pipeline": [{"$match": {"snapshotId": snapshotId}}],
                        "as": "team",
                    }
                },
                {"$unwind": "$team"},
                {
                    "$project": {
                        "_id": 0,
                        "seasonId": {"$literal": Int64(15)},
                        "teamId": "$_id",
                        "teamName": "$team.teamName",
                        "stopCount": {"$toLong": "$stopCount"},
                        "averageMs": {"$round": ["$averageMs", 2]},
                        "fastestMs": 1,
                        "refreshedAt": {"$literal": current["refreshedAt"]},
                    }
                },
                {"$sort": {"teamId": 1}},
            ]
        ),
    )
    compare(
        "Q15",
        db.races.aggregate(
            [
                {
                    "$match": {
                        "snapshotId": snapshotId,
                        "seasonId": Int64(15),
                        "approvedAt": {"$ne": None},
                    }
                },
                {"$unwind": "$entries"},
                {
                    "$group": {
                        "_id": "$entries.driverId",
                        "teamId": {"$first": "$entries.teamId"},
                        "starts": {"$sum": 1},
                        "wins": {"$sum": {"$cond": [{"$eq": ["$entries.finishPosition", 1]}, 1, 0]}},
                        "points": {
                            "$sum": {
                                "$cond": [
                                    {
                                        "$and": [
                                            {"$eq": ["$entries.resultStatus", "CLASSIFIED"]},
                                            {"$lte": ["$entries.finishPosition", 10]},
                                        ]
                                    },
                                    {
                                        "$arrayElemAt": [
                                            [0, 25, 18, 15, 12, 10, 8, 6, 4, 2, 1],
                                            "$entries.finishPosition",
                                        ]
                                    },
                                    0,
                                ]
                            }
                        },
                    }
                },
                {"$set": {"score": {"$add": [{"$multiply": ["$points", 1000]}, "$wins"]}}},
                {"$setWindowFields": {"sortBy": {"score": -1}, "output": {"rank": {"$rank": {}}}}},
                {
                    "$lookup": {
                        "from": "personnel",
                        "localField": "_id",
                        "foreignField": "personnelId",
                        "pipeline": [{"$match": {"snapshotId": snapshotId}}],
                        "as": "driver",
                    }
                },
                {"$unwind": "$driver"},
                {
                    "$lookup": {
                        "from": "teams",
                        "localField": "teamId",
                        "foreignField": "teamId",
                        "pipeline": [{"$match": {"snapshotId": snapshotId}}],
                        "as": "team",
                    }
                },
                {"$unwind": "$team"},
                {
                    "$project": {
                        "_id": 0,
                        "seasonId": {"$literal": Int64(15)},
                        "rank": 1,
                        "driverId": "$_id",
                        "driverName": {"$concat": ["$driver.firstName", " ", "$driver.lastName"]},
                        "teamId": 1,
                        "teamName": "$team.teamName",
                        "starts": 1,
                        "wins": 1,
                        "points": 1,
                    }
                },
                {"$sort": {"rank": 1, "driverId": 1}},
            ]
        ),
    )
    plan = db.maintenance.find(jobs).sort("performedAt", -1).limit(5).hint("job_car_time").explain()
    pprint(plan["queryPlanner"]["winningPlan"])
    pprint(
        {k: plan["executionStats"][k] for k in ("nReturned", "totalKeysExamined", "totalDocsExamined")}
    )


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("action", choices=["schema", "import", "reports", "all"])
    action = parser.parse_args().action
    with MongoClient(
        os.getenv("MONGODB_URI", "mongodb://localhost:27017"), serverSelectionTimeoutMS=5000
    ) as client:
        db = client[os.getenv("MONGODB_DATABASE", "motorsport")]
        if action in ("schema", "all"):
            schema(db)
        if action != "schema":
            data = read_export(
                Path(os.getenv("MC_EXPORT", Path(__file__).with_name("championship.ndjson")))
            )
            if action in ("import", "all"):
                publish(db, data)
            if action in ("reports", "all"):
                reports(db, data)
