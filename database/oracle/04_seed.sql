whenever sqlerror exit failure rollback
set define off
declare
    type words is table of varchar2(80);
    teams words:=words('Crescent Racing','Apex Dynamics','Marlin Motorsport','Atlas Sprint',
        'Polar Arrow','Meridian Works','Sunbird Racing','Copperline Motorsport','Orchid Speed',
        'Falcon Ridge','Alpine Crest','Cobalt Performance','Westwind GP','Granite Motors','Equator Racing');
    cities words:=words('Islamabad','Osaka','Barcelona','Istanbul','Helsinki','Lisbon','Melbourne',
        'Toronto','Kuala Lumpur','Dubai','Zurich','Cape Town','Austin','Milan','Singapore');
    countries words:=words('Pakistan','Japan','Spain','Turkiye','Finland','Portugal','Australia',
        'Canada','Malaysia','UAE','Switzerland','South Africa','USA','Italy','Singapore');
    tracks words:=words('Margalla Ring','Orion Park','Costa Circuit','Bosphorus Raceway','Northern Loop',
        'Estuary GP Park','Harbour Circuit','Maple Speedway','Rainforest Ring','Oasis Circuit',
        'Summit Raceway','Atlantic Park','Lone Star Circuit','Lombardy Loop','Bay Street Circuit');
    first_names words:=words('Amina','Ethan','Sami','Rosa','Omar','Aya','Leo','Noor','Zara','Luca',
        'Maya','Eli','Tara','Bruno','Kai','Farah','Dani','Joel','Hana','Emil');
    surnames words:=words('Khan','Costa','Malik','Tanaka','Moretti','Reed','Lim','Ali','Torres',
        'Cruz','Aslam','Kaya','Hussain','Santos','Murphy','Lin','Singh','Aziz','Park');
    parts words:=words('Power unit','Gearbox','Front wing','Rear wing','Cooling pump','Brake assembly');
    jobs words:=words('Replace brake pads','Inspect gearbox seals','Check wheel alignment',
        'Bleed cooling system','Calibrate clutch','Inspect suspension links');
    pid number;
    tid number;
    pos number;
    venue number;
    rev number;
    start_time timestamp;
    status_code varchar2(12);
    procedure make_staff(id_num number, kind varchar2, detail varchar2,
                         employer number, car_no number, lead_id number) is
    begin
        pid:=id_num;
        add_person(pid,first_names(mod(pid-1,20)+1),surnames(mod(pid*7,19)+1),
                   'staff'||pid||'@example.invalid',kind,detail,employer,car_no,lead_id);
        insert into personnel_phone values(pid,'+12025550'||to_char(pid,'FM000'));
    end;
begin
    insert into user_account values(1,lower(sys_context('USERENV','SESSION_USER')),
        '!NO_APP_LOGIN!'||rawtohex(sys_guid()),'RACE_OFFICIAL',null,1);
    insert into user_account values(2,'league.admin','!NO_APP_LOGIN!'||rawtohex(sys_guid()),'ADMIN',null,1);
    for i in 1..15 loop
        insert into season values(i,2011+i);
        insert into team values(i,'T'||to_char(i,'FM00'),teams(i),countries(i));
        insert into circuit values(i,'C'||to_char(i,'FM00'),tracks(i),cities(i),countries(i),3780+mod(i*431,2563));
        insert into user_account values(i+2,'manager'||i,'!NO_APP_LOGIN!'||rawtohex(sys_guid()),'TEAM_MANAGER',i,1);
        make_staff(100+i,'ENGINEER','Race strategy',i,null,null);
        make_staff(120+i,'ENGINEER','Aerodynamics',i,null,100+i);
        make_staff(200+i,'MECHANIC','Certified race technician',i,null,null);
        for j in 1..3 loop
            insert into car values((j-1)*15+i,i,'CH-'||i||'-'||j,'Series '||chr(64+j)||'-'||i);
        end loop;
        for j in 1..6 loop
            insert into component values((i-1)*6+j,i,'UNIT-'||i||'-'||j,parts(j));
        end loop;
    end loop;
    for i in 1..32 loop
        make_staff(i,'DRIVER','RAC-'||to_char(i,'FM0000'),null,i,null);
    end loop;
    insert into personnel_phone values(1,'+12025550999');
    for s in 1..15 loop
        for d in 1..30 loop
            tid:=mod(d-1,15)+1;
            insert into driver_registration values(s,d,tid,case when d<=15 then 1 else 2 end);
        end loop;
        insert into driver_registration values(s,31,1,null);
        insert into driver_registration values(s,32,1,null);
    end loop;
    for r in 1..60 loop
        venue:=mod(r-1,15)+1;
        start_time:=timestamp '2012-03-08 13:00:00'
            +numtoyminterval(trunc((r-1)/4)*12+mod(r-1,4)*2,'MONTH');
        insert into race(race_id,season_id,circuit_id,round_no,race_name,starts_at,scheduled_laps)
        values(r,ceil(r/4),venue,mod(r-1,4)+1,cities(venue)||' Grand Prix',start_time,58);
        for d in 1..30 loop
            pos:=mod(d*7+r*11,30)+1;
            status_code:=case when r=60 then 'PENDING' when pos=30 then 'DSQ'
                              when pos>=28 then 'DNF' else 'CLASSIFIED' end;
            insert into race_participation values(
                r,d,d,mod(d*13+r,30)+1,status_code,
                case when status_code='CLASSIFIED' then pos end,
                case when r=60 then 0 when status_code='DNF' then 38 else 58 end,
                case when status_code='CLASSIFIED' then 5310000+pos*1230+r*17 end);
            if r<>60 then
                insert into pit_stop values(r,d,1,15+mod(d,9),
                    start_time+numtodsinterval((15+mod(d,9))*92+d,'SECOND'),12200+mod(r*53+d*79,3700));
                if mod(d,3)=0 and status_code='CLASSIFIED' then
                    insert into pit_stop values(r,d,2,40,start_time+numtodsinterval(3680+d,'SECOND'),
                                               13300+mod(r*137+d*47,2000));
                end if;
                if pos in (25,26) then
                    insert into penalty(race_id,driver_id,issued_at,reason,seconds_added)
                    values(r,d,start_time+interval '61' minute,'Pit lane speed limit',5);
                end if;
            end if;
        end loop;
        if r<>60 then
            select revision into rev from race where race_id=r;
            approve_race(r,rev);
        end if;
    end loop;
    for i in 1..90 loop
        tid:=ceil(i/6);
        insert into component_installation values(i,i,tid,timestamp '2025-01-01 09:00:00',timestamp '2025-08-01 09:00:00');
        if mod(i,6)<>0 then
            insert into component_installation values(i+90,i,tid+15,timestamp '2025-08-01 09:00:00',null);
        end if;
    end loop;
    for i in 1..300 loop
        tid:=mod(i-1,15)+1;
        insert into maintenance_record values(i,mod(i-1,30)+1,200+tid,
            timestamp '2025-01-02 09:00:00'+numtodsinterval(i,'DAY'),jobs(mod(i+trunc(i/30),6)+1));
    end loop;
    commit;
end;
/
