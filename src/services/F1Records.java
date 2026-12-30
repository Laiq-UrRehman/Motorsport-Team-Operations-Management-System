package services;

import java.time.*;
import java.util.*;
import java.util.stream.*;
import models.*;
import org.bson.Document;
import static services.Checks.require;

public final class F1Records {
    private F1Records(){}
    private static final Map<String,String> schema=Map.ofEntries(
        Map.entry("drivers","Driver Nationality Numbers"),
        Map.entry("teams","Team Entrant Country Chassis Engine"),
        Map.entry("circuits","Circuit Location Country Metres Turns"),
        Map.entry("races","Round Race Circuit Date Laps Km Weather"),
        Map.entry("entries","Driver Team Number Grid Result Laps Points Time Penalty"),
        Map.entry("stops","Driver Stop Lap Milliseconds Off On"),
        Map.entry("crew","Name Role Team Specialty Lead"),
        Map.entry("fleet","Car Team Chassis Engine Engineer Mechanic"),
        Map.entry("components","Serial Team Component Car"),
        Map.entry("installations","Serial Car Installed Removed"),
        Map.entry("maintenance","Car Serial Mechanic Date Work"));
    private static final Map<String,String> keys=Map.of("drivers","Driver","teams","Team","circuits","Circuit",
            "races","Round","entries","Driver","stops","Driver Stop","crew","Name","fleet","Car","components","Serial");
    private static final Set<String> garage=Set.of("crew","fleet","components","installations","maintenance");
    public static final List<String> TYRES=List.of("Soft","Medium","Hard","Intermediate","Wet","Supersoft","Ultrasoft","Hypersoft");
    public static boolean allowed(History book,UserAccount user,String table){
        if(!schema.containsKey(table))return false;
        return switch(user.roleCode()){
            case ADMIN->true;
            case RACE_OFFICIAL->Set.of("entries","stops","races").contains(table);
            case TEAM_MANAGER->garage.contains(table)&&book.assignment(user.accountId())!=null;
        };
    }
    public static List<String> fields(String table,boolean add){
        var list=new ArrayList<>(List.of(schema.get(table).split(" ")));
        if(!add){
            list.removeAll(List.of(keys.getOrDefault(table,"").split(" ")));
            if(garage.contains(table))list.removeAll(List.of("Team","Role","Serial","Car"));
            if(table.equals("entries"))list.remove("Team");
            if(table.equals("components")){list.remove("Component");list.add("Notes");}
        }
        return list;
    }

    static Document find(History h,String table,String key,Object value) throws ServiceException {
        return h.rows(table).stream().filter(r->Objects.equals(r.get(key),value)).findFirst()
            .orElseThrow(()->new ServiceException(ErrorCode.VALIDATION,"Select a valid "+key.toLowerCase(Locale.ROOT)+"."));
    }
    private static Object parse(String key,String text) throws ServiceException {
        var value=text.strip();
        if(value.isEmpty()&&Set.of("Removed","Lead","Penalty","Time").contains(key))return null;
        require(!value.isEmpty()&&value.length()<=160,"Check "+key+".");
        try{
            switch(key){
                case "Round","Metres","Turns","Stop","Lap","Milliseconds","Laps","Number","Grid","Result","race":
                    if(key.equals("Result")&&Set.of("DNF","DNS","DSQ","DNQ","DNP","NC").contains(value))return value;
                    if(key.equals("Grid")&&value.equals("PL"))return value;
                    int n=Integer.parseInt(value);
                    require(n>=(key.equals("Laps")||key.equals("Grid")?0:1)&&n<=86400000,"Invalid "+key+".");
                    return n;
                case "Penalty","Points","Km":
                    double x=Double.parseDouble(value);
                    require(x>=0&&x<100000&&(!key.equals("Km")||x>0),"Invalid "+key+".");
                    if(!key.equals("Km"))return x;
                    break;
                case "Date","Installed","Removed": LocalDate.parse(value);break;
                case "On","Off":require(TYRES.contains(value),"Unknown compound.");break;
                case "Role":require(Set.of("Engineer","Mechanic").contains(value),"Invalid role.");break;
            }
        }catch(NumberFormatException|DateTimeException e){throw new ServiceException(ErrorCode.VALIDATION,"Check "+key+". Use a number or YYYY-MM-DD for dates.");}
        return value;
    }
    static void change(History h,UserAccount actor,String t,int index,Map<String,String> values,boolean remove)throws ServiceException{
        if(!allowed(h,actor,t))throw new ServiceException(ErrorCode.FORBIDDEN,"You cannot change these records.");
        var list=h.rows(t);
        boolean add=index==-1;
        require(index>=-1&&index<list.size()&&!(remove&&add),"Select a record.");
        var old=add?null:list.get(index);
        var row=add?new Document():new Document(old);
        var fields=fields(t,add);
        boolean event=t.equals("entries")||t.equals("stops");
        if(add&&event)fields.add("race");
        if(!remove){
            require(!values.isEmpty()&&fields.containsAll(values.keySet()),"Invalid field.");
            if(add)require(values.keySet().containsAll(fields),"Incomplete record.");
            for(var pair:values.entrySet())row.put(pair.getKey(),parse(pair.getKey(),pair.getValue()));
            if(t.equals("teams"))require(!"Unassigned".equals(row.get("Team")),"Choose a different team name.");
            if(t.equals("teams")&&add)row.append("Cars",0).append("Drivers",0);
            if(t.equals("drivers")&&add)row.append("Entries",0).append("Wins",0).append("Starts",0).append("Teams","");
            if(t.equals("races")){
                if(add)row.append("State","Draft").append("id",list.stream().mapToInt(r->r.getInteger("id")).max().orElse(0)+1);
                require(LocalDate.parse(row.getString("Date")).getYear()==h.year,"Date must be in the selected season.");
                require(row.getInteger("Laps")>0,"Enter a positive lap count.");
                if(!add&&values.containsKey("Laps"))
                    require(h.event("entries",row).stream().allMatch(e->e.getInteger("Laps",0)<=row.getInteger("Laps"))
                        &&h.event("stops",row).stream().allMatch(e->e.getInteger("Lap")<=row.getInteger("Laps")),"Race shorter than recorded laps.");
                row.put("Metres",find(h,"circuits","Circuit",row.get("Circuit")).get("Metres"));
                if(values.containsKey("Weather"))row.put("WeatherSource","Manual update");
            }
            if(event)validateEvent(h,t,row,old);
            if(garage.contains(t))validateGarage(h,t,row,old);
            if(add&&keys.containsKey(t)){
                var unique=List.of(keys.get(t).split(" "));
                require(list.stream().noneMatch(r->Objects.equals(r.get("race"),row.get("race"))&&
                    unique.stream().allMatch(k->Objects.equals(r.get(k),row.get(k)))),"This record already exists.");
            }
        }
        if(actor.roleCode()==Role.TEAM_MANAGER)
            require(h.assignment(actor.accountId()).equals(row.get("Team")),"Choose a record from your own team.");
        var race=event?find(h,"races","id",row.get("race")):null;
        if(event||t.equals("races"))
            require(!"Approved".equals((event?race:row).get("State")),"Approved races are locked.");
        if(remove){checkDelete(h,t,row);list.remove(index);}
        else if(add)list.add(row);
        else list.set(index,row);
        if(t.equals("races")&&!remove){
            for(var entry:h.event("entries",row))entry.put("Race",row.get("Race"));
            list.sort(Comparator.comparingInt(r->r.getInteger("Round")));
        }
        if(t.equals("teams")){
            var cars=h.rows("cars");
            if(remove)cars.removeIf(c->c.get("Team").equals(row.get("Team")));
            else {
                if(add)cars.add(new Document("Team",row.get("Team")).append("Drivers","").append("Cars",0));
                var line=find(h,"cars","Team",row.get("Team"));
                for(String k:List.of("Entrant","Chassis","Engine"))if(row.containsKey(k))line.put(k,row.get(k));
            }
        }
        if(t.equals("circuits")&&values.containsKey("Metres"))
            for(var e:h.rows("races"))if(e.get("Circuit").equals(row.get("Circuit")))e.put("Metres",row.get("Metres"));
        if(t.equals("entries")&&!"Draft".equals(race.get("State")))results(h,old,remove?null:row);
        if(t.equals("stops"))pits(h);
        if(t.equals("fleet")){
            int count=(int)list.stream().filter(c->c.get("Team").equals(row.get("Team"))).count();
            find(h,"teams","Team",row.get("Team")).put("Cars",count);
            find(h,"cars","Team",row.get("Team")).put("Cars",count);
        }
        if(t.equals("installations")){
            var part=find(h,"components","Serial",row.get("Serial"));
            part.put("Status",list.stream().anyMatch(i->i.get("Serial").equals(row.get("Serial"))&&i.get("Removed")==null)?"Fitted":"Removed");
        }
    }

    static void approve(History h,int id,UserAccount user)throws ServiceException{
        require(user.roleCode()==Role.ADMIN||user.roleCode()==Role.RACE_OFFICIAL,"Only officials or administrators can approve.");
        var race=find(h,"races","id",id);
        require("Draft".equals(race.get("State")),"Choose a draft race.");
        var grid=h.event("entries",race);
        require(grid.stream().filter(e->won(e)==1).count()==1,"Record one winner before approval.");
        race.put("State","Approved");
        race.put("ApprovedBy",user.username());
        race.put("ApprovedAt",Instant.now().toString());
        for(var entry:grid)results(h,null,entry);
        pits(h);
    }
    static List<Document> published(History h,String table){
        var drafts=h.rows("races").stream().filter(r->"Draft".equals(r.get("State"))).map(r->r.get("id")).collect(Collectors.toSet());
        return h.rows(table).stream().filter(e->!drafts.contains(e.get("race"))).toList();
    }

    private static void validateEvent(History h,String table,Document r,Document old)throws ServiceException{
        var race=find(h,"races","id",r.get("race"));
        var entries=h.event("entries",race);
        if(table.equals("entries")){
            find(h,"drivers","Driver",r.get("Driver"));
            find(h,"teams","Team",r.get("Team"));
            r.put("Round",race.get("Round"));r.put("Race",race.get("Race"));
            if(old==null)require(entries.stream().filter(e->e.get("Team").equals(r.get("Team"))).count()<2,"Two drivers already entered for this team.");
            for(String field:List.of("Grid","Result","Number")){
                if(r.get(field) instanceof Integer n&&n>0&&!Objects.equals(n,old==null?null:old.get(field)))
                    require(entries.stream().noneMatch(e->e!=old&&n.equals(e.get(field))),field+" is taken.");
            }
            if(r.get("Laps") instanceof Integer laps && (old==null||!Objects.equals(laps,old.get("Laps"))))
                require(laps<=race.getInteger("Laps"),"Check completed laps.");
        }else{
            var entry=entries.stream().filter(e->e.get("Driver").equals(r.get("Driver"))).findFirst()
                .orElseThrow(()->new ServiceException(ErrorCode.VALIDATION,"Driver is missing from this race."));
            r.put("Team",entry.get("Team"));
            if(old==null||!Objects.equals(r.get("Lap"),old.get("Lap")))
                require(r.getInteger("Lap")<=race.getInteger("Laps"),"Stop exceeds race length.");
            if(old==null||!Objects.equals(r.get("Off"),old.get("Off"))||!Objects.equals(r.get("On"),old.get("On")))r.put("Simulated",false);
        }
    }
    private static void validateGarage(History h,String table,Document r,Document old)throws ServiceException{
        if(r.containsKey("Car")&&!table.equals("fleet")){
            var car=find(h,"fleet","Car",r.get("Car"));
            if(r.containsKey("Team"))require(car.get("Team").equals(r.get("Team")),"Car belongs to another team.");
            r.put("Team",car.get("Team"));
        }
        var team=r.get("Team");
        find(h,"teams","Team",team);
        for(String key:List.of("Lead","Mechanic","Engineer")){
            if(r.get(key)==null)continue;
            var person=find(h,"crew","Name",r.get(key));
            require(person!=old&&team.equals(person.get("Team"))&&
                    person.get("Role").equals(key.equals("Lead")?"Engineer":key),"Check "+key+" and team.");
            if(key.equals("Lead")){
                var visited=new HashSet<Object>();visited.add(r.get("Name"));
                while(person!=null){
                    require(visited.add(person.get("Name")),"Circular reporting line.");
                    person=person.get("Lead")==null?null:find(h,"crew","Name",person.get("Lead"));
                }
            }
        }
        if(table.equals("components")&&old==null)r.put("Status","Removed");
        if(table.equals("maintenance")||table.equals("installations")){
            var part=find(h,"components","Serial",r.get("Serial"));
            require(part.get("Car").equals(r.get("Car")),"Select a component for this car.");
            if(table.equals("installations")){
                r.put("Component",part.get("Component"));
                String from=r.getString("Installed"),until=Objects.toString(r.get("Removed"),"9999-12-31");
                require(from.compareTo(until)<0,"Removal must follow installation.");
                for(var i:h.rows(table))if(i!=old&&r.get("Car").equals(i.get("Car"))&&r.get("Component").equals(i.get("Component")))
                    require(from.compareTo(Objects.toString(i.get("Removed"),"9999-12-31"))>=0||until.compareTo(i.getString("Installed"))<=0,
                        "A component of this type is already installed during that period.");
            }
        }
    }
    private static void checkDelete(History h,String table,Document row)throws ServiceException{
        String key=keys.get(table);
        String msg="Remove dependent records first.";
        if(table.equals("races")){
            require(h.event("entries",row).isEmpty()&&h.event("stops",row).isEmpty(),msg);
            return;
        }
        if(table.equals("entries")){
            require(h.rows("stops").stream().noneMatch(r->r.get("race").equals(row.get("race"))&&r.get("Driver").equals(row.get("Driver"))),msg);
            return;
        }
        if(table.equals("teams"))require(!h.assigned(row.getString("Team")),"Unassign managers first.");
        if(key==null||table.equals("stops"))return;
        for(String other:List.of("races","entries","stops","standings","constructors","crew","fleet","maintenance","installations","components")){
            for(var r:h.rows(other)){
                if(r==row)continue;
                if(table.equals("crew")){
                    for(String field:List.of("Engineer","Mechanic","Lead"))require(!row.get(key).equals(r.get(field)),msg);
                }else require(!row.get(key).equals(r.get(key)),msg);
            }
        }
    }
    private static int started(Document r){
        return r==null||Set.of("DNS","DNQ","DNP").contains(r.get("Result"))?0:1;
    }
    private static int won(Document r){return r!=null&&Integer.valueOf(1).equals(r.get("Result"))?1:0;}
    private static double points(Document r){return r==null?0:((Number)r.get("Points")).doubleValue();}
    private static void results(History h,Document old,Document next)throws ServiceException{
        var row=next==null?old:next;
        var entries=published(h,"entries");
        for(String key:List.of("Driver","Team")){
            var value=row.get(key);
            var matches=entries.stream().filter(e->e.get(key).equals(value)).toList();
            var scores=h.rows(key.equals("Driver")?"standings":"constructors");
            var score=scores.stream().filter(r->r.get(key).equals(value)).findFirst().orElse(null);
            if(score==null&&next!=null){
                score=new Document(key,value).append("Team",row.get("Team")).append("Points",0)
                    .append("Wins",0).append("Starts",0).append("Rank",scores.size()+1);
                scores.add(score);
            }
            if(score!=null){
                score.put("Points",points(score)+points(next)-points(old));
                score.put("Starts",score.getInteger("Starts")+started(next)-started(old));
                score.put("Wins",score.getInteger("Wins")+won(next)-won(old));
                if(matches.isEmpty()&&points(score)==0)scores.remove(score);
                if(points(old)!=points(next)||won(old)!=won(next)||old==null||next==null){
                    scores.sort(Comparator.comparingDouble(F1Records::points).thenComparingInt(s->s.getInteger("Wins")).reversed());
                    for(int i=0;i<scores.size();i++)scores.get(i).put("Rank",i+1);
                }
            }
            if(key.equals("Driver")){
                var d=find(h,"drivers",key,value);
                d.put("Entries",matches.size());d.put("Wins",matches.stream().mapToInt(F1Records::won).sum());
                d.put("Starts",matches.stream().mapToInt(F1Records::started).sum());
                d.put("Teams",matches.stream().map(e->e.getString("Team")).distinct().collect(Collectors.joining(" / ")));
                if(score!=null&&!matches.isEmpty()&&matches.stream().noneMatch(e->e.get("Team").equals(row.get("Team"))))
                    score.put("Team",matches.getLast().get("Team"));
            }else{
                var drivers=matches.stream().map(e->e.getString("Driver")).distinct().toList();
                find(h,"teams","Team",value).put("Drivers",drivers.size());
                find(h,"cars","Team",value).put("Drivers",String.join(" / ",drivers));
            }
        }
    }
    private static void pits(History h){
        var stats=published(h,"stops").stream().collect(Collectors.groupingBy(r->r.getString("Team"),
            Collectors.summarizingInt(r->r.getInteger("Milliseconds"))));
        var pits=new ArrayList<Document>();
        stats.forEach((team,s)->pits.add(new Document("Team",team).append("Stops",(int)s.getCount())
            .append("Mean",Math.round(s.getAverage()*100)/100.0).append("Fastest",s.getMin())));
        pits.sort(Comparator.comparingDouble(p->p.getDouble("Mean")));
        h.replace("pits",pits);
    }
}
