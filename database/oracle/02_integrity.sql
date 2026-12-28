whenever sqlerror exit failure rollback
set define off

create or replace procedure add_person(
    p_id in out number, p_first varchar2, p_last varchar2, p_email varchar2,
    p_kind varchar2, p_detail varchar2, p_team number default null,
    p_number number default null, p_lead number default null
) authid definer as
begin
    savepoint person_start;
    insert into personnel values (p_id, p_first, p_last, p_email)
        returning personnel_id into p_id;
    case p_kind
        when 'DRIVER' then insert into driver values (p_id, p_detail, p_number);
        when 'ENGINEER' then insert into engineer values (p_id, p_team, p_detail, p_lead);
        when 'MECHANIC' then insert into mechanic values (p_id, p_team, p_detail);
        else raise_application_error(-20001, 'Unknown staff subtype');
    end case;
exception when others then
    rollback to person_start;
    raise;
end;
/

create or replace procedure check_subtype(p_id number, p_kind varchar2) as
    n number;
begin
    select personnel_id into n from personnel where personnel_id=p_id for update;
    if p_kind <> 'DRIVER' then
        select count(*) into n from driver where personnel_id=p_id;
        if n>0 then raise_application_error(-20002,'Already a driver'); end if;
    end if;
    if p_kind <> 'ENGINEER' then
        select count(*) into n from engineer where personnel_id=p_id;
        if n>0 then raise_application_error(-20002,'Already an engineer'); end if;
    end if;
    if p_kind <> 'MECHANIC' then
        select count(*) into n from mechanic where personnel_id=p_id;
        if n>0 then raise_application_error(-20002,'Already a mechanic'); end if;
    end if;
end;
/

create or replace trigger driver_identity
before insert or update of personnel_id on driver for each row
begin
    if updating then raise_application_error(-20003,'Immutable identity'); end if;
    check_subtype(:new.personnel_id,'DRIVER');
end;
/

create or replace trigger mechanic_identity
before insert or update of personnel_id, team_id on mechanic for each row
begin
    if updating then raise_application_error(-20003,'Immutable mechanic identity and team'); end if;
    check_subtype(:new.personnel_id,'MECHANIC');
end;
/

create or replace trigger engineer_hierarchy
for insert or update on engineer compound trigger
    before each row is
        n number;
    begin
        if inserting then check_subtype(:new.personnel_id,'ENGINEER');
        elsif :old.personnel_id<>:new.personnel_id or :old.team_id<>:new.team_id then
            raise_application_error(-20003,'Immutable engineer identity and team');
        end if;
        select team_id into n from team where team_id=:new.team_id for update;
    end before each row;
    after statement is
        n number;
    begin
        select count(*) into n from engineer e join engineer s on s.personnel_id=e.supervisor_id
        where e.team_id<>s.team_id;
        if n>0 then raise_application_error(-20004,'Supervisor must be on same team'); end if;
        select count(*) into n from (
            select connect_by_iscycle cycle_found from engineer
            connect by nocycle prior supervisor_id=personnel_id
        ) where cycle_found=1;
        if n>0 then raise_application_error(-20005,'Supervision cycle'); end if;
    end after statement;
end;
/

create or replace trigger car_owner before update of team_id on car for each row
begin
    if :old.team_id<>:new.team_id then raise_application_error(-20006,'Car owner is fixed'); end if;
end;
/
create or replace trigger part_owner before update of team_id on component for each row
begin
    if :old.team_id<>:new.team_id then raise_application_error(-20006,'Component owner is fixed'); end if;
end;
/
create or replace trigger service_team
before insert or update on maintenance_record for each row
declare
    n number;
begin
    select count(*) into n from mechanic m join car c on c.team_id=m.team_id
    where m.personnel_id=:new.mechanic_id and c.car_id=:new.car_id;
    if n=0 then raise_application_error(-20007,'Car and mechanic must belong to the same team'); end if;
end;
/

create or replace trigger fitment_intervals
for insert or update on component_installation compound trigger
    before each row is
        owner_team number;
        car_team number;
    begin
        if updating and (:old.component_id<>:new.component_id or :old.car_id<>:new.car_id) then
            raise_application_error(-20008,'Close the old interval before moving a part');
        end if;
        select team_id into owner_team from component where component_id=:new.component_id for update;
        select team_id into car_team from car where car_id=:new.car_id;
        if owner_team<>car_team then raise_application_error(-20009,'Part belongs to another team'); end if;
    end before each row;
    after statement is
        conflicts number;
    begin
        select count(*) into conflicts
        from component_installation a join component_installation b
          on a.component_id=b.component_id and a.installed_at<b.installed_at
        where a.removed_at is null or b.installed_at<a.removed_at;
        if conflicts>0 then raise_application_error(-20010,'Overlapping component installations'); end if;
    end after statement;
end;
/

create or replace trigger registration_history
before delete or update on driver_registration for each row
declare
    n number;
begin
    if updating and (:old.driver_id<>:new.driver_id or :old.season_id<>:new.season_id
                      or :old.team_id<>:new.team_id) then
        raise_application_error(-20011,'Only a seat may be changed');
    elsif deleting then
        select count(*) into n from race_participation p join race r on r.race_id=p.race_id
        where p.driver_id=:old.driver_id and r.season_id=:old.season_id;
        if n>0 then raise_application_error(-20012,'Registration in use'); end if;
    end if;
end;
/

create or replace trigger fixed_account_scope
before update of username, role_code, team_id on user_account for each row
begin
    if :old.username<>:new.username or :old.role_code<>:new.role_code
       or nvl(:old.team_id,0)<>nvl(:new.team_id,0) then
        raise_application_error(-20013,'Retire the account to change scope');
    end if;
end;
/

create or replace function official_id return number authid definer as
    actor number;
begin
    select account_id into actor from user_account
    where username=lower(sys_context('USERENV','SESSION_USER'))
      and enabled=1 and role_code='RACE_OFFICIAL' for update;
    return actor;
exception when no_data_found then
    raise_application_error(-20014,'Enabled official required');
end;
/

create or replace trigger season_calendar
before update of season_year on season for each row
declare
    n number;
begin
    select count(*) into n from race where season_id=:old.season_id;
    if n>0 and :new.season_year<>:old.season_year then
        raise_application_error(-20015,'Cannot change year of a scheduled season');
    end if;
end;
/

create or replace trigger race_history
before insert or update or delete on race for each row
declare
    n number;
    pending number;
begin
    if not inserting and :old.approved_at is not null then
        raise_application_error(-20016,'Certified race is locked');
    end if;
    if deleting then return; end if;
    if inserting or updating('STARTS_AT') or updating('SEASON_ID') then
        select season_year into n from season where season_id=:new.season_id for update;
        if n<>extract(year from :new.starts_at) then
            raise_application_error(-20017,'Race outside season year');
        end if;
    end if;
    if inserting then
        :new.revision:=1;
        if :new.approved_by is not null or :new.approved_at is not null then
            raise_application_error(-20018,'Create a draft first');
        end if;
    else
        :new.revision:=:old.revision+1;
        if updating('SEASON_ID') or updating('SCHEDULED_LAPS') or updating('STARTS_AT') then
            select count(*) into n from race_participation
            where race_id=:old.race_id and (:old.season_id<>:new.season_id or laps_completed>:new.scheduled_laps);
            if n>0 then raise_application_error(-20019,'Schedule conflicts with entries'); end if;
            select count(*) into n from pit_stop where race_id=:old.race_id
            and (lap_no>:new.scheduled_laps or stopped_at<:new.starts_at);
            if n>0 then raise_application_error(-20020,'Schedule conflicts with stops'); end if;
        end if;
        if :new.approved_by is not null or :new.approved_at is not null then
            if :new.approved_by is null or :new.approved_by<>official_id() then
                raise_application_error(-20021,'Cannot approve as another user');
            end if;
            select count(*), count(case when result_status='PENDING' then 1 end)
            into n,pending from race_participation where race_id=:old.race_id;
            if n=0 or pending>0 then raise_application_error(-20022,'Incomplete grid'); end if;
            select count(*) into n from pit_stop s join race_participation p
            on p.race_id=s.race_id and p.driver_id=s.driver_id
            where s.race_id=:old.race_id and s.lap_no>p.laps_completed;
            if n>0 then raise_application_error(-20023,'Stop beyond completed laps'); end if;
            :new.approved_at:=sys_extract_utc(systimestamp);
        end if;
    end if;
end;
/

create or replace procedure approve_race(p_race_id number, p_revision number) authid definer as
    actor number;
begin
    actor:=official_id();
    update race set approved_by=actor
    where race_id=p_race_id and revision=p_revision and approved_at is null;
    if sql%rowcount<>1 then raise_application_error(-20024,'Missing, stale or certified race'); end if;
end;
/

create or replace procedure touch_draft(p_race number) as
begin
    update race set revision=revision+1 where race_id=p_race and approved_at is null;
    if sql%rowcount<>1 then raise_application_error(-20025,'Missing or certified race'); end if;
end;
/

create or replace trigger participation_rules
before insert or update or delete on race_participation for each row
declare
    edition number;
    lap_limit number;
    seat number;
    driver_team number;
    car_team number;
begin
    if updating and (:old.driver_id<>:new.driver_id or :old.race_id<>:new.race_id) then
        raise_application_error(-20026,'Cannot move an entry');
    end if;
    touch_draft(nvl(:old.race_id,:new.race_id));
    if deleting then return; end if;
    select season_id,scheduled_laps into edition,lap_limit from race where race_id=:new.race_id;
    if :new.laps_completed>lap_limit then raise_application_error(-20027,'Lap limit exceeded'); end if;
    select team_id,active_seat into driver_team,seat from driver_registration
    where season_id=edition and driver_id=:new.driver_id for update;
    select team_id into car_team from car where car_id=:new.car_id for update;
    if driver_team<>car_team or (inserting and seat is null) then
        raise_application_error(-20028,'Invalid seat or car for team');
    end if;
exception when no_data_found then raise_application_error(-20029,'Registration or car missing');
end;
/

create or replace trigger stop_rules
before insert or update or delete on pit_stop for each row
declare
    lap_limit number;
    race_start timestamp;
begin
    if updating and (:old.driver_id<>:new.driver_id or :old.race_id<>:new.race_id) then
        raise_application_error(-20030,'Cannot move a stop');
    end if;
    touch_draft(nvl(:old.race_id,:new.race_id));
    if not deleting then
        select scheduled_laps,starts_at into lap_limit,race_start from race where race_id=:new.race_id;
        if :new.lap_no>lap_limit or :new.stopped_at<race_start then
            raise_application_error(-20031,'Invalid stop lap or time');
        end if;
    end if;
end;
/

create or replace trigger penalty_rules
before insert or update or delete on penalty for each row
declare
    actor number;
begin
    actor:=official_id();
    if updating and (:old.driver_id<>:new.driver_id or :old.race_id<>:new.race_id) then
        raise_application_error(-20032,'Cannot move a sanction');
    end if;
    touch_draft(nvl(:old.race_id,:new.race_id));
end;
/

declare
    n number;
begin
    select count(*) into n from user_errors where attribute='ERROR';
    if n>0 then raise_application_error(-20033,'Check USER_ERRORS for failed compilation'); end if;
end;
/
