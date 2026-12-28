whenever sqlerror exit failure rollback
create role mc_report;
create role mc_operations;
create role mc_official;
create role mc_admin;

grant select on v_approved_results to mc_report;
grant select on v_team_standings to mc_report;
grant select on v_driver_standings to mc_report;

grant select on v_team_maintenance to mc_operations;
grant select on v_my_standings to mc_operations;
grant select on v_my_drivers to mc_operations;
grant select on season to mc_operations;
grant select on circuit to mc_operations;

grant select on v_official_entries to mc_official;
grant execute on approve_race to mc_official;
grant select,insert,update,delete on penalty to mc_official;
grant mc_report to mc_official;

grant execute on add_person to mc_admin;
grant select on v_official_entries to mc_admin;
grant mc_operations,mc_report to mc_admin;
