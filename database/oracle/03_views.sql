whenever sqlerror exit failure rollback

create or replace view v_official_entries as
select r.race_id, r.season_id, p.driver_id,
       d.first_name||' '||d.last_name driver_name,
       t.team_id, t.team_name, p.car_id, p.grid_position, p.result_status,
       p.finish_position, p.laps_completed, p.elapsed_ms, r.revision, r.approved_at
from race r
join race_participation p on p.race_id=r.race_id
join personnel d on d.personnel_id=p.driver_id
join driver_registration g on g.season_id=r.season_id and g.driver_id=p.driver_id
join team t on t.team_id=g.team_id;

create or replace view v_approved_results as
select season_id, race_id, driver_id, driver_name, team_id, team_name,
       result_status, finish_position,
       case when result_status='CLASSIFIED' then
           case finish_position
               when 1 then 25 when 2 then 18 when 3 then 15 when 4 then 12
               when 5 then 10 when 6 then 8 when 7 then 6 when 8 then 4
               when 9 then 2 when 10 then 1 else 0
           end
       else 0 end points
from v_official_entries where approved_at is not null;

create or replace view v_driver_standings as
select season_id, rank() over (partition by season_id order by points desc, wins desc) rank_no,
       driver_id, driver_name, team_id, team_name, starts, wins, points
from (
    select season_id, driver_id, driver_name, team_id, team_name,
           count(*) starts, count(case when finish_position=1 then 1 end) wins, sum(points) points
    from v_approved_results
    group by season_id, driver_id, driver_name, team_id, team_name
);

create or replace view v_team_standings as
select season_id, rank() over (partition by season_id order by points desc, wins desc) rank_no,
       team_id, team_name, starts, wins, points
from (
    select season_id, team_id, team_name, count(*) starts,
           count(case when finish_position=1 then 1 end) wins, sum(points) points
    from v_approved_results
    group by season_id, team_id, team_name
);

create or replace function is_schema_owner return number authid definer as
begin
    if sys_context('USERENV','SESSION_USER') = $$plsql_unit_owner then return 1; end if;
    return 0;
end;
/

create or replace view v_my_teams as
select t.team_id from team t
where is_schema_owner()=1
or exists (
    select 1 from user_account a where a.enabled=1
      and a.username=lower(sys_context('USERENV','SESSION_USER'))
      and (a.role_code='ADMIN' or a.team_id=t.team_id)
);

create or replace view v_team_maintenance as
select c.team_id, c.car_id, c.chassis_no, m.maintenance_id,
       m.mechanic_id, m.performed_at, m.work_summary
from maintenance_record m join car c on c.car_id=m.car_id
join v_my_teams scope on scope.team_id=c.team_id;

create or replace view v_my_standings as
select s.* from v_team_standings s join v_my_teams scope on scope.team_id=s.team_id;

create or replace view v_my_drivers as
select s.* from v_driver_standings s join v_my_teams scope on scope.team_id=s.team_id;
