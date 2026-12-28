package services;

import java.time.LocalDate;
import java.util.*;
import org.bson.Document;

final class Workshop {
    private static final String[] FIRST = ("Nora Felix Elias Mira Sami Leila Noah Alba Hugo Mila "
            + "Theo Iris Lina Omar Elena Marco Amira Luca Rina Leon").split(" ");
    private static final String[] LAST = ("Vale Keller Moreau Silva Rahman Ellis Romano Sato Hart Duarte "
            + "Neri Malik Costa Fischer Park Torres Shah Taylor Bell Arora Novak Singh Rios Byrne").split(" ");
    private static final String[] PARTS = {"Engine","Gearbox","Front wing","Rear wing","Brake assembly","Floor"};
    private static final String[] CODES = {"EN","GB","FW","RW","BR","FL"};
    private static final String[] TASKS = {"Check oil pressure","Inspect gear ratios","Set flap angle",
            "Check mounting points","Inspect brake wear","Inspect floor edges"};

    private final Map<String,List<Document>> tables = new HashMap<>();
    private final int year;

    Workshop(History book,int year) {
        this.year=year;
        var names=book.rows("cars").stream().map(c->c.getString("Team")).sorted().toList();
        for (var car:book.rows("cars")) {
            String team=car.getString("Team");
            int index=names.indexOf(team);
            var rounds=new TreeSet<Integer>();
            for(var e:book.rows("entries")) if(team.equals(e.get("Team"))) rounds.add(e.getInteger("Round"));
            var dates=book.rows("races").stream().filter(r->rounds.contains(r.getInteger("Round")))
                    .map(r->LocalDate.parse(r.getString("Date"))).sorted().toList();
            String lead=staff(team,index*5,"Engineer","Race engineering",null);
            for(int slot=1;slot<=car.getInteger("Cars");slot++) {
                String id="%d-%02d-%s".formatted(year,index+1,slot==1?"A":"B");
                String engineer=staff(team,index*5+slot,"Engineer",slot==1?"Vehicle dynamics":"Performance",lead);
                String mechanic=staff(team,index*5+slot+2,"Mechanic",slot==1?"Assembly":"Systems",engineer);
                row("fleet",team,id).append("Chassis",car.get("Chassis")).append("Engine",car.get("Engine"))
                        .append("Engineer",engineer).append("Mechanic",mechanic);
                equip(team,id,mechanic,dates,index+slot);
            }
        }
        tables.get("maintenance").sort(Comparator.comparing((Document d)->d.getString("Date")).reversed());
    }

    List<Document> rows(String table) {return tables.get(table);}

    private Document row(String table,String team,String car) {
        var record=new Document("Team",team);
        if(car!=null)record.append("Car",car);
        tables.computeIfAbsent(table,k->new ArrayList<>()).add(record);
        return record;
    }

    private String staff(String team,int n,String role,String specialty,String lead) {
        int key=(year-History.FIRST)*65+n;
        String name=FIRST[key%FIRST.length]+" "+LAST[(key/FIRST.length+7*key)%LAST.length];
        row("crew",team,null).append("Name",name).append("Role",role)
                .append("Specialty",specialty).append("Lead",lead);
        return name;
    }

    private void equip(String team,String car,String mechanic,List<LocalDate> dates,int offset) {
        String[] fitted=new String[PARTS.length];
        LocalDate start=dates.getFirst().minusDays(5);
        for(int p=0;p<PARTS.length;p++) {
            boolean replace=p==2||p==4;
            LocalDate change=dates.get(dates.size()/2+(p==2?-1:1)).minusDays(2);
            fitted[p]=install(team,car,p,1,start,replace?change:null);
            if(replace) install(team,car,p,2,change,null);
        }
        for(int i=0;i<dates.size();i++) {
            int p=(i+offset)%PARTS.length;
            LocalDate date=dates.get(i).minusDays(1);
            if(i==dates.size()/2-1 || i==dates.size()/2+1) {
                int swap=i==dates.size()/2-1?2:4;
                fitted[swap]=car+"-"+CODES[swap]+"02";
                job(team,car,mechanic,date.minusDays(1),fitted[swap],"Replace "+PARTS[swap].toLowerCase(Locale.ROOT));
            }
            job(team,car,mechanic,date,fitted[p],TASKS[p]);
        }
    }

    private String install(String team,String car,int p,int revision,LocalDate from,LocalDate until) {
        String serial=car+"-"+CODES[p]+"0"+revision;
        row("components",team,car).append("Serial",serial).append("Component",PARTS[p])
                .append("Status",until==null?"Fitted":"Removed");
        row("installations",team,car).append("Serial",serial).append("Component",PARTS[p])
                .append("Installed",from.toString()).append("Removed",until==null?null:until.toString());
        return serial;
    }

    private void job(String team,String car,String mechanic,LocalDate date,String serial,String work) {
        row("maintenance",team,car).append("Date",date.toString()).append("Serial",serial)
                .append("Mechanic",mechanic).append("Work",work);
    }
}
