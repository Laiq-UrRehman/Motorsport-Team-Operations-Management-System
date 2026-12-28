whenever oserror exit failure rollback
whenever sqlerror exit failure rollback
set echo off feedback off heading off pagesize 0 linesize 32767 trimspool on verify off tab off termout off
set define off
set transaction read only;
spool championship.ndjson replace

select json_object(
    'type' value 'SEASON',
    'seasonId' value to_char(season_id,'TM9'),
    'seasonYear' value season_year
) from season order by season_id;

select json_object(
    'type' value 'CIRCUIT',
    'circuitId' value to_char(circuit_id,'TM9'),
    'circuitCode' value circuit_code,
    'circuitName' value circuit_name,
    'city' value city,
    'country' value country,
    'lengthM' value length_m
) from circuit order by circuit_id;

select json_object(
    'type' value 'TEAM',
    'teamId' value to_char(team_id,'TM9'),
    'teamCode' value team_code,
    'teamName' value team_name,
    'country' value country
) from team order by team_id;

select json_object(
    'type' value 'USER_ACCOUNT',
    'accountId' value to_char(account_id,'TM9'),
    'username' value username,
    'roleCode' value role_code,
    'teamId' value to_char(team_id,'TM9'),
    'enabled' value enabled
) from user_account order by account_id;

select json_object(
    'type' value 'RACE',
    'raceId' value to_char(race_id,'TM9'),
    'seasonId' value to_char(season_id,'TM9'),
    'circuitId' value to_char(circuit_id,'TM9'),
    'roundNo' value round_no,
    'raceName' value race_name,
    'startsAt' value to_char(starts_at,'YYYY-MM-DD"T"HH24:MI:SS.FF3"Z"'),
    'scheduledLaps' value scheduled_laps,
    'revision' value revision,
    'approvedBy' value to_char(approved_by,'TM9'),
    'approvedAt' value to_char(approved_at,'YYYY-MM-DD"T"HH24:MI:SS.FF3"Z"')
) from race order by race_id;

select json_object(
    'type' value 'PERSONNEL',
    'personnelId' value to_char(personnel_id,'TM9'),
    'firstName' value first_name,
    'lastName' value last_name,
    'email' value email
) from personnel order by personnel_id;

select json_object(
    'type' value 'PERSONNEL_PHONE',
    'personnelId' value to_char(personnel_id,'TM9'),
    'phoneNumber' value phone_number
) from personnel_phone order by personnel_id, phone_number;

select json_object(
    'type' value 'DRIVER',
    'personnelId' value to_char(personnel_id,'TM9'),
    'licenceNo' value licence_no,
    'racingNumber' value racing_number
) from driver order by personnel_id;

select json_object(
    'type' value 'ENGINEER',
    'personnelId' value to_char(personnel_id,'TM9'),
    'teamId' value to_char(team_id,'TM9'),
    'specialty' value specialty,
    'supervisorId' value to_char(supervisor_id,'TM9')
) from engineer order by personnel_id;

select json_object(
    'type' value 'MECHANIC',
    'personnelId' value to_char(personnel_id,'TM9'),
    'teamId' value to_char(team_id,'TM9'),
    'qualification' value qualification
) from mechanic order by personnel_id;

select json_object(
    'type' value 'DRIVER_REGISTRATION',
    'seasonId' value to_char(season_id,'TM9'),
    'driverId' value to_char(driver_id,'TM9'),
    'teamId' value to_char(team_id,'TM9'),
    'activeSeat' value active_seat
) from driver_registration order by season_id, driver_id;

select json_object(
    'type' value 'CAR',
    'carId' value to_char(car_id,'TM9'),
    'teamId' value to_char(team_id,'TM9'),
    'chassisNo' value chassis_no,
    'modelName' value model_name
) from car order by car_id;

select json_object(
    'type' value 'RACE_PARTICIPATION',
    'raceId' value to_char(race_id,'TM9'),
    'driverId' value to_char(driver_id,'TM9'),
    'carId' value to_char(car_id,'TM9'),
    'gridPosition' value grid_position,
    'resultStatus' value result_status,
    'finishPosition' value finish_position,
    'lapsCompleted' value laps_completed,
    'elapsedMs' value to_char(elapsed_ms,'TM9')
) from race_participation order by race_id, driver_id;

select json_object(
    'type' value 'PIT_STOP',
    'raceId' value to_char(race_id,'TM9'),
    'driverId' value to_char(driver_id,'TM9'),
    'stopNo' value stop_no,
    'lapNo' value lap_no,
    'stoppedAt' value to_char(stopped_at,'YYYY-MM-DD"T"HH24:MI:SS.FF3"Z"'),
    'durationMs' value duration_ms
) from pit_stop order by race_id, driver_id, stop_no;

select json_object(
    'type' value 'PENALTY',
    'penaltyId' value to_char(penalty_id,'TM9'),
    'raceId' value to_char(race_id,'TM9'),
    'driverId' value to_char(driver_id,'TM9'),
    'issuedAt' value to_char(issued_at,'YYYY-MM-DD"T"HH24:MI:SS.FF3"Z"'),
    'reason' value reason,
    'secondsAdded' value seconds_added
) from penalty order by penalty_id;

select json_object(
    'type' value 'COMPONENT',
    'componentId' value to_char(component_id,'TM9'),
    'teamId' value to_char(team_id,'TM9'),
    'serialNo' value serial_no,
    'partType' value part_type
) from component order by component_id;

select json_object(
    'type' value 'COMPONENT_INSTALLATION',
    'installationId' value to_char(installation_id,'TM9'),
    'componentId' value to_char(component_id,'TM9'),
    'carId' value to_char(car_id,'TM9'),
    'installedAt' value to_char(installed_at,'YYYY-MM-DD"T"HH24:MI:SS.FF3"Z"'),
    'removedAt' value to_char(removed_at,'YYYY-MM-DD"T"HH24:MI:SS.FF3"Z"')
) from component_installation order by installation_id;

select json_object(
    'type' value 'MAINTENANCE_RECORD',
    'maintenanceId' value to_char(maintenance_id,'TM9'),
    'carId' value to_char(car_id,'TM9'),
    'mechanicId' value to_char(mechanic_id,'TM9'),
    'performedAt' value to_char(performed_at,'YYYY-MM-DD"T"HH24:MI:SS.FF3"Z"'),
    'workSummary' value work_summary
) from maintenance_record order by maintenance_id;

select json_object('type' value 'Q06','teamId' value to_char(a.team_id,'TM9'),
                   'stopCount' value count(*),'averageMs' value round(avg(s.duration_ms),2),
                   'fastestMs' value min(s.duration_ms))
from v_approved_results a join pit_stop s on s.race_id=a.race_id and s.driver_id=a.driver_id
where a.season_id=15 group by a.team_id having count(*)>=3 order by a.team_id;

select json_object('type' value 'Q07','driverId' value to_char(p.driver_id,'TM9'),
                   'chassisNo' value c.chassis_no,'teamId' value to_char(g.team_id,'TM9'))
from race_participation p join race r on r.race_id=p.race_id
join driver_registration g on g.season_id=r.season_id and g.driver_id=p.driver_id
join car c on c.car_id=p.car_id where p.race_id=57 order by p.driver_id;

select json_object('type' value 'Q08','carId' value to_char(c.car_id,'TM9'),
                   'jobs' value count(m.maintenance_id))
from car c left join maintenance_record m on m.car_id=c.car_id group by c.car_id order by c.car_id;

select json_object('type' value 'Q15','seasonId' value to_char(season_id,'TM9'),
                   'rank' value rank_no,'driverId' value to_char(driver_id,'TM9'),
                   'driverName' value driver_name,'teamId' value to_char(team_id,'TM9'),
                   'teamName' value team_name,'starts' value starts,'wins' value wins,'points' value points)
from v_driver_standings where season_id=15 order by rank_no,driver_id;

select json_object('type' value 'TOTALS','entries' value count(*),
                   'points' value nvl(sum(points),0)) from v_approved_results;
spool off
rollback;
set termout on feedback on heading on pagesize 100
