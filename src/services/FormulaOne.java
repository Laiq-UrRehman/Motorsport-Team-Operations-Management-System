package services;

import database.DatabaseConfig;
import models.*;
import org.bson.Document;
import java.io.*;
import java.util.*;
import com.mongodb.client.model.ReplaceOptions;
import static services.Checks.require;
import static models.Role.ADMIN;

public final class FormulaOne {
    private final Session session;
    private final DatabaseConfig config;
    FormulaOne(Session session,DatabaseConfig config) {
        this.session=session;
        this.config=config;
    }

    public boolean ready() throws ServiceException {
        boolean installed=session.read(db->db.number("select count(*) from user_tables where table_name='F1_SEASON'")==1);
        if(!installed)return false;
        long count=session.read(db->db.number("select count(*) from f1_season"));
        if(count==0 && session.currentUser().roleCode()==ADMIN) {
            session.write(db->{
                db.execute("lock table f1_season in exclusive mode");
                if(db.number("select count(*) from f1_season")!=0)return null;
                for(int year=History.FIRST;year<=History.LAST;year++){
                    try {
                        String json=new History(year).json();
                        db.change("insert into f1_season(season_year,payload,original_payload) values(?,?,?)",
                            year,new StringReader(json),new StringReader(json));
                    } catch(IOException e) {
                        throw new ServiceException(ErrorCode.DATABASE,"Missing F1 season "+year);
                    }
                }
                return null;
            },ADMIN);
            count=session.read(db->db.number("select count(*) from f1_season"));
        }
        require(count==0||count==History.LAST-History.FIRST+1,"Incomplete F1 import. Check F1_SEASON.");
        return count>0;
    }

    public History load(int year) throws ServiceException {
        return session.read(db->db.one("select payload,revision from f1_season where season_year=?",
                r->History.stored(r.getString(1),r.getLong(2)),year));
    }

    public List<Document> circuitHistory(String circuit) throws ServiceException {
        return session.read(db->{
            var seasons=new HashMap<Integer,Document>();
            for(var doc:db.list("select payload from f1_season",r->Document.parse(r.getString(1))))
                seasons.put(doc.getInteger("year"),doc);
            return History.circuitHistory(circuit,seasons::get);
        });
    }

    @FunctionalInterface private interface Change {
        void run(History data,database.OracleDao db) throws java.sql.SQLException,ServiceException;
    }
    private void update(History book,Change change,Role... roles) throws ServiceException {
        session.write(db->{
            var current=db.one("select payload,revision from f1_season where season_year=? for update",
                r->History.stored(r.getString(1),r.getLong(2)),book.year);
            if(current.revision!=book.revision)
                throw new ServiceException(ErrorCode.CONFLICT,"Season changed. Reload before editing.");
            change.run(current,db);
            db.change("update f1_season set payload=?,revision=revision+1 where season_year=? and revision=?",
                new StringReader(current.json()),book.year,current.revision);
            return null;
        },roles);
    }
    public void assign(History book,UserAccount user,String team) throws ServiceException {
        update(book,(h,db)->{
            var account=new database.AccountDao(db).find(user.accountId());
            require(account.roleCode()==Role.TEAM_MANAGER,"Select a manager.");
            h.assign(user.accountId(),team);
        },ADMIN);
    }
    public void createManager(History book,String username,String team,char[] password) throws ServiceException {
        try {
            update(book,(h,db)->{
                String name=Checks.text(username,60).toLowerCase(Locale.ROOT);
                require(name.matches("[a-z0-9][a-z0-9._-]*"),"Invalid username.");
                var owner=F1Records.find(h,"teams","Team",team);
                String code="F1"+UUID.nameUUIDFromBytes(team.getBytes(java.nio.charset.StandardCharsets.UTF_8))
                    .toString().replace("-","").substring(0,10).toUpperCase(Locale.ROOT);
                var ids=db.list("select team_id from team where team_code=? and team_name=?",r->r.getLong(1),code,team);
                long key=ids.isEmpty()?db.insert("insert into team(team_code,team_name,country) values(?,?,?)",
                    "TEAM_ID",code,team,owner.getString("Country")):ids.getFirst();
                var user=new database.AccountDao(db).create(name,Role.TEAM_MANAGER,key,true,Passwords.hash(password));
                h.assign(user.accountId(),team);
            },ADMIN);
        } finally { Passwords.clear(password); }
    }
    public void approve(History book,int race) throws ServiceException {
        update(book,(h,db)->F1Records.approve(h,race,session.currentUser()),ADMIN,Role.RACE_OFFICIAL);
    }
    public void save(History book,String table,int index,Map<String,String> fields) throws ServiceException {
        update(book,(h,db)->F1Records.change(h,session.currentUser(),table,index,fields,false));
    }
    public void delete(History book,String table,int index) throws ServiceException {
        update(book,(h,db)->F1Records.change(h,session.currentUser(),table,index,Map.of(),true));
    }
    public record Snapshot(long revision,List<Document> rows){}
    public void refreshAll() throws ServiceException {
        session.permit(ADMIN);
        var seasons=session.read(db->db.list("select payload,revision from f1_season order by season_year",
                r->History.stored(r.getString(1),r.getLong(2))));
        for(var season:seasons) publish(season);
    }

    private void publish(History season) throws ServiceException {
        try {
            var key=new Document("_id",season.year);
            var next=new Document(key).append("revision",season.revision).append("stops",F1Records.published(season,"stops"));
            config.mongo().getCollection("f1_pit_snapshots").replaceOne(
                    new Document(key).append("revision",new Document("$lte",season.revision)),
                    next,new ReplaceOptions().upsert(true));
        } catch(com.mongodb.MongoException e){throw DatabaseConfig.analyticsUnavailable();}
    }

    public Snapshot pitReport(int year) throws ServiceException {
        long current=session.read(db->db.number("select revision from f1_season where season_year=?",year));
        try {
            var collection=config.mongo().getCollection("f1_pit_snapshots");
            var key=new Document("_id",year);
            var results=collection.aggregate(List.of(
                new Document("$match",key),
                new Document("$unwind","$stops"),
                Document.parse("""
                    {"$group":{"_id":"$stops.Team","revision":{"$first":"$revision"},
                    "Stops":{"$sum":1},"Mean":{"$avg":"$stops.Milliseconds"},"Fastest":{"$min":"$stops.Milliseconds"}}}
                    """),
                Document.parse("""
                    {"$project":{"Team":"$_id","revision":1,"Stops":1,"Mean":{"$round":["$Mean",2]},"Fastest":1}}
                    """),
                new Document("$sort",new Document("Mean",1))
            )).into(new ArrayList<>());
            return new Snapshot(results.isEmpty()||results.getFirst().getLong("revision")!=current?0:current,results);
        } catch(com.mongodb.MongoException e){throw DatabaseConfig.analyticsUnavailable();}
    }
}
