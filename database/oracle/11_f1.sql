whenever sqlerror exit failure rollback
begin
    if user in ('SYS','SYSTEM') then
        raise_application_error(-20001,'Connect as the Motorsport schema owner.');
    end if;
    declare
        n number;
    begin
        select count(*) into n from user_tables where table_name in ('USER_ACCOUNT','RACE','TEAM');
        if n <> 3 then raise_application_error(-20002,'Install the league first.'); end if;
        select count(*) into n from user_tables where table_name='F1_SEASON';
        if n=0 then
            for t in (select table_name from user_tables where table_name in (
                'SEASON',
                'CIRCUIT',
                'TEAM',
                'USER_ACCOUNT',
                'RACE',
                'PERSONNEL',
                'PERSONNEL_PHONE',
                'DRIVER',
                'ENGINEER',
                'MECHANIC',
                'DRIVER_REGISTRATION',
                'CAR',
                'RACE_PARTICIPATION',
                'PIT_STOP',
                'PENALTY',
                'COMPONENT',
                'COMPONENT_INSTALLATION',
                'MAINTENANCE_RECORD')) loop
                select count(*) into n from user_tables where table_name='PRE_F1_'||t.table_name;
                if n=0 then
                    execute immediate 'create table PRE_F1_'||t.table_name||' as select a.*'||
                        case when t.table_name='USER_ACCOUNT' then ', a.session_version' else '' end||
                        ' from '||t.table_name||' a';
                end if;
            end loop;
            execute immediate 'create table f1_season (
                season_year number(4) primary key check (season_year between 2012 and 2026),
                revision number(10) default 1 not null,
                payload clob not null check (payload is json),
                original_payload clob not null check (original_payload is json)
            )';
        end if;
    end;
end;
/
create or replace view f1_driver as
select s.season_year, j.* from f1_season s,
    json_table(s.payload, '$.drivers[*]' columns (
        f_driver varchar2(500) path '$.Driver',
        f_nationality varchar2(500) path '$.Nationality',
        f_numbers varchar2(500) path '$.Numbers',
        f_teams varchar2(500) path '$.Teams'
    )) j;

create or replace view f1_team as
select s.season_year, j.* from f1_season s,
    json_table(s.payload, '$.teams[*]' columns (
        f_team varchar2(500) path '$.Team',
        f_entrant varchar2(500) path '$.Entrant',
        f_country varchar2(500) path '$.Country',
        f_chassis varchar2(500) path '$.Chassis'
    )) j;

create or replace view f1_circuit as
select s.season_year, j.* from f1_season s,
    json_table(s.payload, '$.circuits[*]' columns (
        f_circuit varchar2(500) path '$.Circuit',
        f_location varchar2(500) path '$.Location',
        f_country varchar2(500) path '$.Country',
        f_metres number path '$.Metres',
        f_turns varchar2(500) path '$.Turns'
    )) j;

create or replace view f1_race as
select s.season_year, j.* from f1_season s,
    json_table(s.payload, '$.races[*]' columns (
        f_id number path '$.id',
        f_round number path '$.Round',
        f_race varchar2(500) path '$.Race',
        f_circuit varchar2(500) path '$.Circuit',
        f_date varchar2(500) path '$.Date',
        f_utc varchar2(500) path '$.UTC',
        f_laps number path '$.Laps',
        f_km varchar2(500) path '$.Km',
        f_weather varchar2(500) path '$.Weather',
        f_weathersource varchar2(500) path '$.WeatherSource'
    )) j;

create or replace view f1_entry as
select s.season_year, j.* from f1_season s,
    json_table(s.payload, '$.entries[*]' columns (
        f_race number path '$.race',
        f_driver varchar2(500) path '$.Driver',
        f_team varchar2(500) path '$.Team',
        f_number varchar2(500) path '$.Number',
        f_grid varchar2(500) path '$.Grid',
        f_result varchar2(500) path '$.Result',
        f_laps number path '$.Laps',
        f_points number path '$.Points',
        f_time varchar2(500) path '$.Time',
        f_penalty varchar2(500) path '$.Penalty'
    )) j;

create or replace view f1_stop as
select s.season_year, j.* from f1_season s,
    json_table(s.payload, '$.stops[*]' columns (
        f_race number path '$.race',
        f_driver varchar2(500) path '$.Driver',
        f_team varchar2(500) path '$.Team',
        f_stop number path '$.Stop',
        f_lap number path '$.Lap',
        f_milliseconds number path '$.Milliseconds',
        f_off varchar2(500) path '$.Off',
        f_on varchar2(500) path '$.On',
        f_simulated varchar2(500) path '$.Simulated'
    )) j;

create or replace view f1_car as
select s.season_year, j.* from f1_season s,
    json_table(s.payload, '$.fleet[*]' columns (
        f_car varchar2(500) path '$.Car',
        f_team varchar2(500) path '$.Team',
        f_chassis varchar2(500) path '$.Chassis',
        f_engine varchar2(500) path '$.Engine',
        f_engineer varchar2(500) path '$.Engineer',
        f_mechanic varchar2(500) path '$.Mechanic'
    )) j;

create or replace view f1_component as
select s.season_year, j.* from f1_season s,
    json_table(s.payload, '$.components[*]' columns (
        f_serial varchar2(500) path '$.Serial',
        f_car varchar2(500) path '$.Car',
        f_team varchar2(500) path '$.Team',
        f_component varchar2(500) path '$.Component',
        f_status varchar2(500) path '$.Status'
    )) j;

create or replace view f1_crew as
select s.season_year, j.* from f1_season s,
    json_table(s.payload, '$.crew[*]' columns (
        f_name varchar2(500) path '$.Name',
        f_team varchar2(500) path '$.Team',
        f_role varchar2(500) path '$.Role',
        f_specialty varchar2(500) path '$.Specialty',
        f_lead varchar2(500) path '$.Lead'
    )) j;

create or replace view f1_maintenance as
select s.season_year, j.* from f1_season s,
    json_table(s.payload, '$.maintenance[*]' columns (
        f_date varchar2(500) path '$.Date',
        f_car varchar2(500) path '$.Car',
        f_serial varchar2(500) path '$.Serial',
        f_mechanic varchar2(500) path '$.Mechanic',
        f_work varchar2(500) path '$.Work'
    )) j;

create or replace view f1_installation as
select s.season_year, j.* from f1_season s,
    json_table(s.payload, '$.installations[*]' columns (
        f_serial varchar2(500) path '$.Serial',
        f_car varchar2(500) path '$.Car',
        f_installed varchar2(500) path '$.Installed',
        f_removed varchar2(500) path '$.Removed'
    )) j;

create or replace view f1_standing as
select s.season_year, j.* from f1_season s,
    json_table(s.payload, '$.standings[*]' columns (
        f_rank varchar2(500) path '$.Rank',
        f_driver varchar2(500) path '$.Driver',
        f_team varchar2(500) path '$.Team',
        f_points number path '$.Points',
        f_wins number path '$.Wins',
        f_starts number path '$.Starts'
    )) j;

create or replace view f1_constructor as
select s.season_year, j.* from f1_season s,
    json_table(s.payload, '$.constructors[*]' columns (
        f_rank varchar2(500) path '$.Rank',
        f_team varchar2(500) path '$.Team',
        f_points number path '$.Points',
        f_wins number path '$.Wins',
        f_starts number path '$.Starts'
    )) j;

prompt F1 schema ready. Sign in as administrator in the updated app to load seasons.
