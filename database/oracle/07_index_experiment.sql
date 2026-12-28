whenever sqlerror exit failure rollback
set linesize 180 pagesize 100
select /*+ no_index(m ix_job_car_time) */ maintenance_id,performed_at,work_summary
from maintenance_record m where car_id=1 and performed_at>=timestamp '2025-08-01 00:00:00'
order by performed_at desc;
explain plan set statement_id='MC_NO_JOB_INDEX' for
select /*+ no_index(m ix_job_car_time) */ maintenance_id,performed_at,work_summary
from maintenance_record m where car_id=1 and performed_at>=timestamp '2025-08-01 00:00:00'
order by performed_at desc;
select * from table(dbms_xplan.display('PLAN_TABLE','MC_NO_JOB_INDEX','BASIC +ROWS +COST'));

select /*+ index(m ix_job_car_time) */ maintenance_id,performed_at,work_summary
from maintenance_record m where car_id=1 and performed_at>=timestamp '2025-08-01 00:00:00'
order by performed_at desc;
explain plan set statement_id='MC_WITH_JOB_INDEX' for
select /*+ index(m ix_job_car_time) */ maintenance_id,performed_at,work_summary
from maintenance_record m where car_id=1 and performed_at>=timestamp '2025-08-01 00:00:00'
order by performed_at desc;
select * from table(dbms_xplan.display('PLAN_TABLE','MC_WITH_JOB_INDEX','BASIC +ROWS +COST'));
rollback;
