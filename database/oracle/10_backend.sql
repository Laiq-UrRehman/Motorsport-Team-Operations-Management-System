whenever sqlerror exit failure rollback
alter table user_account add (session_version number(18) invisible default 1 not null);

create or replace trigger invalidate_logins
before update of password_hash, enabled on user_account for each row
begin
    if :old.password_hash <> :new.password_hash or :old.enabled <> :new.enabled then
        :new.session_version := :old.session_version + 1;
    end if;
end;
/

create or replace package mc_actor authid definer as
    procedure bind_login(p_account number, p_version number);
    function current_official return number;
end;
/
create or replace package body mc_actor as
    login_id number;
    login_version number;

    procedure bind_login(p_account number, p_version number) is
        n number;
    begin
        if sys_context('USERENV','SESSION_USER') <> $$plsql_unit_owner then
            raise_application_error(-20014,'Trusted connection required');
        end if;
        select account_id into n from user_account
        where account_id=p_account and session_version=p_version and enabled=1 for update;
        login_id := n;
        login_version := p_version;
    exception when no_data_found then
        raise_application_error(-20034,'Session expired');
    end;

    function current_official return number is
        actor number;
    begin
        if login_id is null then
            select account_id into actor from user_account
            where username=lower(sys_context('USERENV','SESSION_USER'))
              and role_code='RACE_OFFICIAL' and enabled=1 for update;
        else
            select account_id into actor from user_account
            where account_id=login_id and session_version=login_version
              and role_code='RACE_OFFICIAL' and enabled=1 for update;
        end if;
        return actor;
    exception when no_data_found then
        raise_application_error(-20014,'Enabled official required');
    end;
end;
/

create or replace function official_id return number authid definer as
begin
    return mc_actor.current_official();
end;
/
