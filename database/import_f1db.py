import csv
import hashlib
import io
import json
import sys
from collections import Counter, defaultdict
from pathlib import Path
from zipfile import ZipFile

SOURCE = 'https://github.com/f1db/f1db/releases/tag/v2026.23.0'
archive = Path(sys.argv[1])
if hashlib.sha256(archive.read_bytes()).hexdigest() != '4507ecb6ccdaba59a65432bcf2645bee9473a5d7ee04e70295c420a57a353780':
    raise ValueError('Expected f1db-csv.zip from ' + SOURCE)
source = ZipFile(archive)
def read(table):
    with source.open('f1db-' + table + '.csv') as raw:
        return list(csv.DictReader(io.TextIOWrapper(raw, encoding='utf-8-sig')))

def index(name):
    return {r['id']:r for r in read(name)}

def number(x):
    return int(x) if x.isdigit() else float(x) if x else None

def unique(values):
    return ' / '.join(dict.fromkeys(values))

countries, tracks, grands, teams, people, models = map(index,
    ['countries','circuits','grands-prix','constructors','drivers','chassis'])
entrants = index('entrants')
engines = index('engines')
tables = {n:read(n) for n in ['races','races-race-results','races-pit-stops','seasons-entrants-chassis','seasons-entrants-engines',
                               'seasons-driver-standings','seasons-constructor-standings']}
target = Path(__file__).resolve().parents[1] / 'resources' / 'f1'
target.mkdir(exist_ok=True)
for year in range(2012,2027):
    def season(table):
        return [r for r in tables[table] if int(r['year']) == year]
    def team(r):
        if year == 2018 and r['constructorId']=='force-india':
            return 'Racing Point Force India' if int(r['round'])>=13 else 'Force India'
        return teams[r['constructorId']]['name']
    def driver(r):
        return people[r['driverId']]['name']
    history = dict(year=year,credit='Adapted seasonal extracts from F1DB, CC BY 4.0',
                   source=SOURCE,license='https://creativecommons.org/licenses/by/4.0/')
    races = season('races')
    results = season('races-race-results')
    stops = season('races-pit-stops')
    circuits = {}
    events = {}
    for r in races:
        track = tracks[r['circuitId']]
        name = grands[r['grandPrixId']]['fullName']
        length = r['courseLength']
        circuits[r['circuitId'],length] = dict(Circuit=track['fullName'],Location=track['placeName'],
            Country=countries[track['countryId']]['name'],Metres=round(1000*float(length)),Turns=number(r['turns']))
        events[r['id']] = dict(id=int(r['id']),Round=int(r['round']),Race=name,Circuit=track['fullName'],
            Date=r['date'],UTC=r['time'] or None,Laps=int(r['laps']),Km=r['distance'],Metres=round(1000*float(length)))
    history['races'] = list(events.values())
    history['circuits'] = list(circuits.values())
    by_team, by_driver = defaultdict(list), defaultdict(list)
    appearances = Counter()
    entries = []
    for r in results:
        t = team(r)
        by_team[t].append(r)
        by_driver[r['driverId']].append(r)
        appearances[t,r['raceId']] += 1
        entries.append(dict(race=int(r['raceId']),Round=int(r['round']),Race=events[r['raceId']]['Race'],
            Driver=driver(r),Team=t,Number=int(r['driverNumber']),Grid=number(r['gridPositionNumber']) or r['gridPositionText'] or '—',
            Result=number(r['positionNumber']) or r['positionText'],Laps=number(r['laps']),Points=number(r['points']) or 0,
            Time=r['time'] or r['gap'] or r['reasonRetired'] or '—',Penalty=number(r['timePenalty'])))
    assert max(appearances.values())<=2
    history['entries'] = entries
    history['drivers'] = []
    history['standings'] = []
    history['teams'] = []
    history['constructors'] = []
    history['cars'] = []
    def stats(key,rows):
        return {key:sum(r['positionText'] not in ('DNQ','DNS','DNP') for r in rows),
                'Wins':sum(r['positionNumber']=='1' for r in rows)}
    for key,rows in by_driver.items():
        history['drivers'].append(dict(Driver=driver(rows[0]),Numbers=unique(r['driverNumber'] for r in rows),
             Teams=unique(team(r) for r in rows),Nationality=countries[people[key]['nationalityCountryId']]['name'],
             Entries=len(rows),**stats('Starts',rows)))
    for r in season('seasons-driver-standings'):
        rows=by_driver[r['driverId']]
        history['standings'].append(dict(Rank=int(r['positionNumber']),Driver=driver(r),
            Team=unique(team(x) for x in rows),Points=number(r['points']),**stats('Starts',rows)))
    for r in season('seasons-constructor-standings'):
        key=r['constructorId']
        t=teams[key]['name']
        if year==2018 and key=='force-india' and r['positionText']!='EX':
            t='Racing Point Force India'
        rows=by_team[t]
        history['constructors'].append(dict(Rank=number(r['positionNumber']) or r['positionText'],Team=t,
            Points=number(r['points']),**stats('Starts',rows)))
        cars = max(appearances[t,r['raceId']] for r in rows)
        designs=[m for m in season('seasons-entrants-chassis') if m['constructorId']==key]
        if year==2018 and key=='force-india':
            designs=[m for m in designs if m['entrantId'].startswith('racing-point') == (t=='Racing Point Force India')]
        chassis=unique(models[m['chassisId']]['name'] for m in designs)
        entrant=unique(entrants[m['entrantId']]['name'] for m in designs)
        engine=unique(engines[e['engineId']]['fullName'] for e in season('seasons-entrants-engines')
                      if e['constructorId']==key and e['entrantId'] in {m['entrantId'] for m in designs})
        assert chassis and entrant and engine, (year,t)
        history['teams'].append(dict(Team=t,Entrant=entrant,Country=countries[teams[key]['countryId']]['name'],
            Drivers=len(set(x['driverId'] for x in rows)),Cars=cars,Chassis=chassis))
        history['cars'].append(dict(Team=t,Entrant=entrant,Chassis=chassis,Engine=engine,Cars=cars,Drivers=unique(driver(x) for x in rows)))
    assert {r['Team'] for r in history['teams']}==set(by_team)
    history['stops'] = [dict(race=int(r['raceId']),Driver=driver(r),Team=team(r),Stop=int(r['stop']),
                        Lap=int(r['lap']),Milliseconds=int(r['timeMillis'])) for r in stops]
    history['pits'] = []
    for t in by_team:
        times=[s['Milliseconds'] for s in history['stops'] if s['Team']==t]
        if times:
            history['pits'].append(dict(Team=t,Stops=len(times),Mean=round(sum(times)/len(times),2),Fastest=min(times)))
    history['pits'].sort(key=lambda t:t['Mean'])
    print(year,len(events),len(by_driver),len(by_team),len(stops))
    (target/f'{year}.json').write_text(json.dumps(history,ensure_ascii=False,indent=1)+'\n',encoding='utf-8')
