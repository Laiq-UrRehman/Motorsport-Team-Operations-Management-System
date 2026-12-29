package services;

import database.DatabaseConfig;
import models.*;
import org.bson.Document;
import java.io.*;
import java.util.*;
import java.time.LocalDate;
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

    private static final Map<String,String> EDITABLE=Map.ofEntries(
        Map.entry("drivers","Nationality"),Map.entry("teams","Entrant Country"),
        Map.entry("circuits","Location Country Turns"),Map.entry("races","Race Date Weather"),
        Map.entry("entries","Time"),Map.entry("stops","Milliseconds Off On"),
        Map.entry("fleet","Chassis Engine"),Map.entry("components","Status"),
        Map.entry("crew","Specialty"),Map.entry("maintenance","Work")
    );
    public static List<String> fields(String table){
        return EDITABLE.containsKey(table)?List.of(EDITABLE.get(table).split(" ")):List.of();
    }

    public void edit(History book,String table,int index,Map<String,String> values) throws ServiceException {
        session.write(db->{
            var current=db.one("select payload,revision from f1_season where season_year=? for update",
                r->History.stored(r.getString(1),r.getLong(2)),book.year);
            if(current.revision!=book.revision)
                throw new ServiceException(ErrorCode.CONFLICT,"Season changed. Switch seasons and try again.");
            apply(current,table,index,values);
            db.change("update f1_season set payload=?,revision=revision+1 where season_year=? and revision=?",
                new StringReader(current.json()),book.year,current.revision);
            return null;
        },ADMIN);
    }

    static void apply(History book,String table,int index,Map<String,String> values) throws ServiceException {
        require(!values.isEmpty()&&fields(table).containsAll(values.keySet()),"Invalid field.");
        require(index>=0&&index<book.rows(table).size(),"Record unavailable.");
        var row=book.rows(table).get(index);
        for(var change:values.entrySet()){
            String key=change.getKey(),value=change.getValue().strip();
            require(!value.isEmpty()&&value.length()<=120,"Enter 1–120 characters for "+key+".");
            switch(key){
                case "Milliseconds","Turns" -> {
                    int number;
                    try {number=Integer.parseInt(value);}
                    catch(NumberFormatException ex){number=0;}
                    require(number>0&&number<=(key.equals("Turns")?200:86400000),"Invalid "+key+".");
                    row.put(key,number);
                }
                case "Date" -> {
                    try {require(LocalDate.parse(value).getYear()==book.year,"Choose a date within this season.");}
                    catch(java.time.DateTimeException e){throw new ServiceException(ErrorCode.VALIDATION,"Use YYYY-MM-DD.");}
                    row.put(key,value);
                }
                case "Off","On" -> {
                    require(Set.of("Soft","Medium","Hard","Intermediate","Wet","Supersoft","Ultrasoft","Hypersoft").contains(value),"Unknown tyre compound.");
                    row.put(key,value);
                    row.put("Simulated",false);
                }
                default -> row.put(key,value);
            }
            if(key.equals("Weather"))row.put("WeatherSource","Administrator update");
        }
        if(table.equals("races"))
            for(var e:book.event("entries",row))e.put("Race",row.get("Race"));
        if(table.equals("teams")&&values.containsKey("Entrant"))
            for(var car:book.rows("cars"))if(car.get("Team").equals(row.get("Team")))car.put("Entrant",row.get("Entrant"));
        if(table.equals("stops")){
            var stats=book.rows("stops").stream().filter(s->s.get("Team").equals(row.get("Team")))
                    .mapToInt(s->s.getInteger("Milliseconds")).summaryStatistics();
            for(var p:book.rows("pits"))if(p.get("Team").equals(row.get("Team")))
                p.append("Mean",Math.round(stats.getAverage()*100)/100.0).append("Fastest",stats.getMin());
        }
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
            var next=new Document(key).append("revision",season.revision).append("stops",season.rows("stops"));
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
