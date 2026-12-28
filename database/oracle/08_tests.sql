whenever sqlerror exit failure rollback
set serveroutput on
set define off
declare
    n number;
    old_revision number;
    key_id number;
    procedure reject_change(stmt varchar2, expected number) is
    begin
        begin
            execute immediate stmt;
        exception when others then
            if sqlcode=expected then return; end if;
            raise;
        end;
        raise_application_error(-20100,'Invalid change succeeded: '||stmt);
    end;
    procedure check_count(actual number, wanted number, test_name varchar2) is
    begin
        if actual<>wanted then raise_application_error(-20101,test_name||' got '||actual); end if;
    end;
begin
    savepoint test_start;
    select count(*) into n from v_approved_results;
    check_count(n,1770,'Approved entries');
    select count(*) into n from v_approved_results where result_status in ('DSQ','DNF') and points<>0;
    check_count(n,0,'Unclassified scores');
    select sum(points) into n from v_team_standings;
    check_count(n,59*101,'Total points');
    select count(*) into n from personnel p where
        (select count(*) from driver d where d.personnel_id=p.personnel_id)
      + (select count(*) from engineer e where e.personnel_id=p.personnel_id)
      + (select count(*) from mechanic m where m.personnel_id=p.personnel_id) <> 1;
    check_count(n,0,'Staff completeness');

    reject_change('update driver_registration set active_seat=1 where season_id=15 and driver_id=31',-1);
    reject_change('update driver_registration set team_id=2 where season_id=15 and driver_id=1',-20011);
    reject_change('delete from driver_registration where season_id=15 and driver_id=1',-20012);
    reject_change('insert into mechanic values (1,1,''Technician'')',-20002);
    reject_change('update engineer set supervisor_id=121 where personnel_id=101',-20005);
    reject_change('update engineer set supervisor_id=102 where personnel_id=121',-20004);
    reject_change('update maintenance_record set mechanic_id=202 where maintenance_id=1',-20007);
    reject_change(q'[insert into component_installation values(null,1,1,
        timestamp '2025-06-01 00:00:00',timestamp '2025-06-10 00:00:00')]',-20010);
    reject_change('update race set race_name=''Invalid edit'' where race_id=1',-20016);
    reject_change('delete from pit_stop where race_id=1 and driver_id=1',-20025);
    reject_change('update race set approved_by=2 where race_id=60',-20021);
    select revision into old_revision from race where race_id=60;
    reject_change('begin approve_race(60,0); end;',-20024);
    reject_change('begin approve_race(60,'||old_revision||'); end;',-20022);
    reject_change('update race_participation set car_id=2 where race_id=60 and driver_id=1',-20028);
    reject_change('update race_participation set car_id=16 where race_id=60 and driver_id=1',-1);
    reject_change('update race_participation set grid_position=1 where race_id=60 and driver_id=1',-1);
    reject_change(q'[insert into pit_stop values(60,1,1,1,timestamp '2026-09-08 13:01:00',0)]',-2290);
    update race_participation set result_status='CLASSIFIED',finish_position=1 where race_id=60 and driver_id=1;
    reject_change(q'[update race_participation set result_status='CLASSIFIED',finish_position=1
                      where race_id=60 and driver_id=2]',-1);
    update user_account set enabled=0 where account_id=1;
    reject_change('begin approve_race(60,31); end;',-20014);
    rollback to test_start;

    savepoint sheet_start;
    insert into race(season_id,circuit_id,round_no,race_name,starts_at,scheduled_laps)
    values(15,1,9,'Rollback GP',timestamp '2026-10-01 11:00:00',52) returning race_id into key_id;
    insert into race_participation(race_id,driver_id,car_id,grid_position) values(key_id,1,1,1);
    begin
        insert into race_participation(race_id,driver_id,car_id,grid_position) values(key_id,2,2,1);
        raise_application_error(-20102,'Duplicate grid was accepted');
    exception when dup_val_on_index then
        rollback to sheet_start;
    end;
    select count(*) into n from race where race_id=key_id;
    check_count(n,0,'Header rollback');
    select count(*) into n from race_participation where race_id=key_id;
    check_count(n,0,'Detail rollback');
    dbms_output.put_line('PASS: standings, identities, access, race rules, garage and rollback');
end;
/

rollback;
