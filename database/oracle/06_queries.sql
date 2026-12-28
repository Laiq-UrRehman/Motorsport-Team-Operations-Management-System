whenever sqlerror exit failure rollback
set pagesize 1000 linesize 240 trimspool on
column team_name format a26
column driver_name format a26
column race_name format a32
column work_summary format a30
column engineer_name format a26
column supervisor_name format a26
column circuit_name format a32

prompt Q01 - Which selected season rounds start within this calendar window?
select race_id, starts_at, season_id from race
where season_id in (14,15)
  and starts_at between timestamp '2025-05-01 00:00:00' and timestamp '2026-08-31 23:59:59.999'
order by starts_at;

prompt Q02 - Which gearboxes are still fitted, and where?
select c.serial_no,i.car_id from component c
join component_installation i on i.component_id=c.component_id
where upper(c.part_type) like 'GEAR%' and i.removed_at is null
order by i.car_id;

prompt Q03 - How long are the circuits matching a search in kilometres?
select initcap(circuit_name) circuit_name,round(length_m/1000,2) km from circuit
where lower(circuit_name) like '%circuit%' order by km desc;

prompt Q04 - How did the entries finish on the date of round 57?
select r.race_id,p.driver_id,to_char(trunc(r.starts_at),'YYYY-MM-DD') race_date,
       round(p.elapsed_ms/1000,3) elapsed_seconds,
       case p.result_status when 'CLASSIFIED' then 'Place '||to_char(p.finish_position)
            when 'DSQ' then 'Disqualified' when 'DNF' then 'Retired' else 'Awaiting result' end outcome
from race r join race_participation p on r.race_id=p.race_id
where r.race_id=57 order by p.grid_position;

prompt Q05 - Which teams have at least two official starts in season 15?
select team_id,count(*) starts,sum(points) points from v_approved_results
where season_id=15 group by team_id having count(*)>=2 order by points desc,team_id;

prompt Q06 - Which teams recorded at least three approved stops in season 15?
select a.team_id,count(*) stop_count,round(avg(s.duration_ms),2) average_ms,min(s.duration_ms) fastest_ms
from v_approved_results a join pit_stop s on s.race_id=a.race_id and s.driver_id=a.driver_id
where a.season_id=15 group by a.team_id having count(*)>=3 order by a.team_id;

prompt Q07 - Which driver used each chassis and team at race 57?
select p.driver_id,c.chassis_no,g.team_id
from race_participation p join race r on r.race_id=p.race_id
join driver_registration g on g.season_id=r.season_id and g.driver_id=p.driver_id
join car c on c.car_id=p.car_id where p.race_id=57 order by p.driver_id;

prompt Q08 - How many maintenance jobs does each car have, including zero?
select c.car_id,count(m.maintenance_id) jobs from car c
left join maintenance_record m on m.car_id=c.car_id group by c.car_id order by c.car_id;

prompt Q09 - Who supervises each engineer?
select e.personnel_id,p.first_name||' '||p.last_name engineer_name,
       s.personnel_id supervisor_id,nvl(sp.last_name,'Team lead') supervisor_name
from engineer e join personnel p on p.personnel_id=e.personnel_id
left join engineer s on s.personnel_id=e.supervisor_id
left join personnel sp on sp.personnel_id=s.personnel_id order by e.team_id,e.personnel_id;

prompt Q10 - Which stops in race 57 beat the overall average?
select race_id,driver_id,stop_no,duration_ms from pit_stop
where race_id=57 and duration_ms<(select avg(duration_ms) from pit_stop)
order by duration_ms,driver_id,stop_no;

prompt Q11 - Which active drivers represent teams based in Pakistan or Japan?
select driver_id,team_id from driver_registration
where season_id=15 and active_seat is not null
  and team_id in (select team_id from team where country in ('Pakistan','Japan'))
order by team_id,driver_id;

prompt Q12 - Which drivers have ever received a time penalty?
select d.personnel_id driver_id,d.racing_number from driver d
where exists (select 1 from penalty p where p.driver_id=d.personnel_id)
order by driver_id;

prompt Q13 - Which drivers entered either race, both races, or only the first?
with first_grid as (select driver_id from race_participation where race_id=57),
     next_grid as (select driver_id from race_participation where race_id=58),
     either_grid as (select driver_id from first_grid union select driver_id from next_grid),
     both_grids as (select driver_id from first_grid intersect select driver_id from next_grid),
     first_only as (select driver_id from first_grid minus select driver_id from next_grid)
select 'EITHER' set_label,driver_id from either_grid
union all select 'BOTH',driver_id from both_grids
union all select 'FIRST_ONLY',driver_id from first_only order by 1,2;

prompt Q14 - Which inactive registrations have never been used this season?
savepoint trial_removal;
select g.season_id,g.driver_id from driver_registration g
where g.season_id=15 and g.active_seat is null and not exists (
    select 1 from race r join race_participation p on p.race_id=r.race_id
    where r.season_id=g.season_id and p.driver_id=g.driver_id
);
delete from driver_registration g
where g.season_id=15 and g.active_seat is null and not exists (
    select 1 from race r join race_participation p on p.race_id=r.race_id
    where r.season_id=g.season_id and p.driver_id=g.driver_id
);
rollback to trial_removal;
select count(*) restored_inactive from driver_registration where season_id=15 and active_seat is null;

prompt Q15 - What are the official season 15 driver standings?
select * from v_driver_standings where season_id=15 order by rank_no,driver_id;

prompt Q16 - Which maintenance jobs are visible to this account?
select * from v_team_maintenance order by performed_at desc,maintenance_id;

rollback;
