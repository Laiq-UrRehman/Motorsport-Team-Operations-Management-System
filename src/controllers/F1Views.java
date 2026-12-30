package controllers;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import javafx.geometry.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.shape.Rectangle;
import org.bson.Document;
import services.History;
import services.F1Records;
import static controllers.Widgets.*;

final class F1Views {
    private final ShellController app;
    private final History book;
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("dd MMM yyyy",Locale.ENGLISH);

    F1Views(ShellController app,History book) {this.app=app;this.book=book;}

    private Grid<Document> grid(String name,List<Document> rows,String fields) {
        Grid<Document> grid=new Grid<>(rows,name);
        for(String spec:fields.split(" ")) {
            String[] parts=spec.split(":");
            String key=parts[0];
            String heading=parts.length>2?parts[2].replace('_',' '):key;
            int width=Integer.parseInt(parts[1]);
            grid.col(heading,width,r->r.get(key));
            setOrdering(grid.table.getColumns().getLast());
            var column=grid.table.getColumns().getLast();
            if(key.equals("Off")||key.equals("On"))Tyre.cells(column);
            column.setMinWidth(Math.min(Integer.parseInt(parts[1]),heading.length()*7+30));
        }
        if(name.equals("drivers"))grid.teamColor(r->book.mainTeam(r.getString("Driver")));
        if(name.equals("races")) {
            for(var column:grid.table.getColumns())
                if(column.getText().equals("Circuit"))circuitFlags(column);
        }
        if(!name.equals("cars")&&rows==book.rows(name))controls(grid,name,null);
        if(name.equals("cars")&&rows==book.rows("fleet"))controls(grid,"fleet",null);
        if(name.equals("personnel")&&rows==book.rows("crew"))controls(grid,"crew",null);
        return grid;
    }

    private void controls(Grid<Document> grid,String table,Document event){
        var user=app.session.currentUser();
        if(book!=app.data.history||!F1Records.allowed(book,user,table))return;
        var editor=new Editors(app);
        if(event!=null&&"Approved".equals(event.get("State")))return;
        grid.add("Add",()->editor.record(book,table,null,event));
        java.util.function.Predicate<Document> writable=r->
            (!app.is(models.Role.TEAM_MANAGER)||Objects.equals(book.assignment(user.accountId()),r.get("Team")))
            &&!"Approved".equals(r.get("State"));
        grid.action("Edit",writable,r->editor.record(book,table,r,event));
        grid.action("Delete",writable,r->{
            int index=java.util.stream.IntStream.range(0,book.rows(table).size())
                .filter(i->book.rows(table).get(i)==r).findFirst().orElseThrow();
            if(app.confirm("Delete this record from "+book.year+" "+table+"?"))
                app.commit(()->app.session.formulaOne().delete(book,table,index));
        });
    }

    private void pits(boolean refresh){
        var grid=grid("teams",book.rows("pits"),"Team:240 Stops:100 Mean:180:Mean_(ms) Fastest:180:Fastest_(ms)");
        var status=label("Checking MongoDB…","muted");
        var tools=row(10,status,gap());
        if(app.is(models.Role.ADMIN))tools.getChildren().add(button("Refresh from Oracle","primary",()->pits(true)));
        var panel=new VBox(12,tools,grid);
        VBox.setVgrow(grid,Priority.ALWAYS);
        app.content(panel);
        app.run(()->{
            var f1=app.session.formulaOne();
            if(refresh)f1.refreshAll();
            return f1.pitReport(book.year);
        },snapshot->{
            if(snapshot.revision()!=book.revision()){
                status.setText("Oracle · MongoDB refresh needed");
                return;
            }
            var report=grid("teams",snapshot.rows(),"Team:240 Stops:100 Mean:180:Mean_(ms) Fastest:180:Fastest_(ms)");
            VBox.setVgrow(report,Priority.ALWAYS);
            panel.getChildren().set(1,report);
            status.setText("MongoDB · "+book.year+" · revision "+snapshot.revision());
        },message->status.setText("Oracle · "+message));
    }

    private String country(String circuit) {
        return book.rows("circuits").stream().filter(c->circuit.equals(c.get("Circuit")))
                .findFirst().orElseThrow().getString("Country");
    }

    private <T> void circuitFlags(TableColumn<Document,T> column) {
        column.setCellFactory(c->new TableCell<>() {
            @Override protected void updateItem(T value,boolean empty) {
                super.updateItem(value,empty);
                String circuit=empty||value==null?null:value.toString();
                setText(circuit);
                setGraphic(circuit==null?null:Identity.flag(country(circuit)));
                setGraphicTextGap(8);
                setTooltip(circuit==null?null:new Tooltip(circuit));
            }
        });
    }

    private static <T> void setOrdering(TableColumn<Document,T> column) {
        column.setComparator((a,b)->{
            if (a instanceof Number x && b instanceof Number y) return Double.compare(x.doubleValue(),y.doubleValue());
            if (a instanceof Number) return -1;
            if (b instanceof Number) return 1;
            return Objects.toString(a,"").compareToIgnoreCase(Objects.toString(b,""));
        });
        if(Identity.decorated(column.getText()))return;
        column.setCellFactory(c->new TableCell<>() {
            @Override protected void updateItem(T value,boolean empty) {
                super.updateItem(value,empty);
                String text=empty?null:Objects.toString(value,"—");
                setText(text);
                setTooltip(text!=null && text.length()>12?new Tooltip(text):null);
            }
        });
    }

    void open(String page) {
        switch(page) {
            case "Overview" -> overview();
            case "Calendar" -> calendar();
            case "Standings" -> app.tabs(
                app.tab("Drivers",grid("drivers",book.rows("standings"),"Rank:75 Driver:185 Team:210 Starts:80 Wins:80 Points:95")),
                app.tab("Constructors",grid("teams",book.rows("constructors"),"Rank:85 Team:225 Starts:140:Car_starts Wins:85 Points:110")));
            case "Teams" -> directory("teams","Team:225 Entrant:220 Country:145 Chassis:110 Cars:130:Max_cars_/_GP Drivers:130:Season_drivers", "Team");
            case "Drivers" -> directory("drivers","Driver:185 Numbers:100:Race_no. Teams:220 Nationality:155 Entries:85 Starts:85 Wins:70","Driver");
            case "Garage" -> garage();
            case "Personnel" -> personnel();
            case "Circuits" -> circuits();
            case "Pit analysis" -> pits(false);
        }
    }

    private static final String PARTS="Component:150 Serial:180 Team:155 Car:125 Status:105 Notes:140";
    private static final String FITMENTS="Component:140 Serial:165 Team:150 Car:120 Installed:115 Removed:115";
    private static final String JOBS="Date:115 Team:135 Car:115 Serial:155 Mechanic:145 Work:210";

    private List<Document> matching(String table,String field,Object value) {
        return book.rows(table).stream().filter(r->value.equals(r.get(field))).toList();
    }

    private void garage() {
        var cars=grid("cars",book.rows("fleet"),
                "Team:140 Car:115 Chassis:115 Engine:235 Engineer:130 Mechanic:135");
        var parts=grid("components",book.rows("components"),PARTS);
        var fits=grid("installations",book.rows("installations"),FITMENTS);
        var jobs=grid("maintenance",book.rows("maintenance"),JOBS);
        var tabs=new TabPane(app.tab("Cars",cars),app.tab("Components",parts),
                app.tab("Installations",fits),app.tab("Maintenance",jobs),
                app.tab("Line-ups",grid("teams",book.rows("cars"),
                        "Team:175 Chassis:155:Model Cars:130:Max_cars_/_GP Drivers:380:Season_drivers")));
        cars.action("History",c->{
            String car=c.getString("Car");
            app.detail(c.getString("Team")+"   /   "+car,()->app.content(tabs),
                    new TabPane(app.tab("Components",grid("components",matching("components","Car",car),PARTS)),
                            app.tab("Installations",grid("installations",matching("installations","Car",car),FITMENTS)),
                            app.tab("Maintenance",grid("maintenance",matching("maintenance","Car",car),JOBS))));
        });
        parts.action("History",p->{
            String serial=p.getString("Serial");
            app.detail(p.getString("Component")+"   /   "+serial,()->app.content(tabs),
                    new TabPane(app.tab("Installations",grid("installations",matching("installations","Serial",serial),FITMENTS)),
                            app.tab("Maintenance",grid("maintenance",matching("maintenance","Serial",serial),JOBS))));
        });
        app.content(tabs);
    }

    private void personnel() {
        var crew=grid("personnel",book.rows("crew"),"Name:160 Role:120 Team:155 Specialty:180 Lead:155:Reports_to");
        crew.action("Details",person->{
            String name=person.getString("Name");
            String field="Mechanic".equals(person.get("Role"))?"Mechanic":"Engineer";
            var cars=matching("fleet",field,name);
            if(cars.isEmpty())cars=matching("fleet","Team",person.get("Team"));
            var ids=cars.stream().map(c->c.getString("Car")).toList();
            var jobs=book.rows("maintenance").stream().filter(j->ids.contains(j.get("Car"))).toList();
            app.detail(name+"   /   "+person.getString("Specialty"),()->app.content(crew),
                    new TabPane(app.tab("Assigned cars",grid("cars",cars,"Team:140 Car:115 Chassis:130 Engineer:155 Mechanic:155")),
                            app.tab("Car maintenance",grid("maintenance",jobs,JOBS))));
        });
        app.content(crew);
    }

    private void directory(String table,String fields,String key) {
        var list=grid(table,book.rows(table),fields);
        if(key.equals("Team"))Identity.teamLogos(list.table.getColumns().getFirst(),book.year);
        list.action("History",item->{
            var entries=book.rows("entries").stream().filter(r->r.get(key).equals(item.get(key))).toList();
            var results=grid("entries",entries,"Round:80 Race:190 Driver:170 Team:150 "+(key.equals("Driver")?"":"Number:65:No. ")+"Grid:65 Result:75 Points:85");
            var history=new VBox(12);
            VBox.setVgrow(results,Priority.ALWAYS);
            results.action("View race",entry->race(book.rows("races").stream()
                    .filter(r->r.get("id").equals(entry.get("race"))).findFirst().orElseThrow(),
                    ()->app.content(history)));
            if(key.equals("Driver")) {
                String name=item.getString(key), team=book.mainTeam(name);
                String nation=item.getString("Nationality");

                var details=row(9,Identity.flag(nation),label(nation+"   ·   "+team,"raceInfo"));
                var title=row(12,new Rectangle(4,30,javafx.scene.paint.Color.web(Identity.color(team))),label(name,"raceTitle"));
                var back=button("←   Back","secondary",()->app.content(list));
                var profile=new VBox(9,row(12,back,label(book.year+"   /   #"+item.get("Numbers"),"kicker")),
                        title,details,label(item.get("Starts")+" starts   ·   "+item.get("Wins")+" wins","raceInfo"));
                var header=driverBanner(name,team,profile);
                history.getChildren().addAll(header,results);
            } else {
                String team=item.getString("Team");
                var car=matching("cars","Team",team).getFirst();
                var country=item.getString("Country");
                var back=button("←   Back","secondary",()->app.content(list));
                var lineUp=label(car.getString("Drivers"),"raceInfo");
                lineUp.setWrapText(true);
                var profile=new VBox(9,row(12,back,label("TEAM   /   "+book.year,"kicker")),
                        label(team,"raceTitle"),row(9,Identity.flag(country),label(country+"   ·   "+car.get("Chassis"),"raceInfo")),
                        lineUp);
                history.getChildren().addAll(teamBanner(team,profile),results);
            }
            app.content(history);
        });
        app.content(list);
    }

    private HBox teamBanner(String team,Region profile) {
        var badge=new StackPane(Identity.logo(book.year,team,182));
        var banner=row(14,profile,gap(),badge);
        banner.setMinHeight(225);
        banner.setMaxHeight(225);
        banner.setPadding(new Insets(12,30,12,30));
        profile.setMinWidth(0);
        if(profile instanceof VBox box)box.setAlignment(Pos.CENTER_LEFT);
        profile.prefWidthProperty().bind(banner.widthProperty().multiply(.60));
        badge.prefWidthProperty().bind(banner.widthProperty().multiply(.30));
        banner.setStyle("-fx-background-radius:10; -fx-background-color:linear-gradient(to right,#e9e8e0 44%,"
                +Identity.color(team)+"30 100%);");
        return banner;
    }

    private Region driverBanner(String name,String team,VBox profile) {
        String color=Identity.color(team);
        profile.setAlignment(Pos.CENTER_LEFT);
        var portrait=Identity.uniform(book.year,team,name);
        if(portrait==null) {
            var face=new StackPane(Identity.face(name));
            int size=Identity.HEADSHOT_SIZE;
            face.setStyle("-fx-background-color:"+color+"44; -fx-background-radius:"+size/2+";");
            face.setMinSize(size,size);
            face.setMaxSize(size,size);
            return teamBanner(team,row(20,face,profile));
        }
        var header=new StackPane(portrait,profile);
        profile.setPickOnBounds(false);
        StackPane.setAlignment(portrait,Pos.BOTTOM_RIGHT);
        StackPane.setMargin(portrait,new Insets(0,55,0,0));
        profile.setPadding(new Insets(12,0,12,30));
        header.setStyle("-fx-background-radius:10; -fx-background-color:linear-gradient(to right, #e9e8e0 44%, "
                +color+"30 100%);");
        header.setMinHeight(225);
        header.setMaxHeight(225);
        return header;
    }

    private void circuits() {
        var list=grid("circuits",book.rows("circuits"),
                "Circuit:290 Location:180 Country:170 Metres:120:Lap_(m) Turns:80");
        list.action("History",venue->app.run(()->app.session.formulaOne().circuitHistory(venue.getString("Circuit")),
                events->circuit(venue,events,()->app.content(list))));
        app.content(list);
    }

    private void circuit(Document venue,List<Document> events,Runnable back) {
        String name=venue.getString("Circuit"), country=venue.getString("Country");
        var title=label(name,"raceTitle");
        title.setWrapText(true);
        var location=row(9,Identity.flag(country),label(venue.getString("Location")+"   ·   "+country,"raceInfo"));
        String lap=String.format(Locale.ROOT,"%.3f km per lap   ·   %s turns",
                venue.getInteger("Metres")/1000.0,venue.get("Turns"));
        var profile=new VBox(9,row(12,button("←   Back","secondary",back),label("CIRCUIT   /   "+app.data.season.seasonYear(),"kicker")),
                title,location,label(lap,"raceInfo"));
        var header=circuitBanner(name,profile);
        var races=grid("races",events,"Date:120 Race:220 Driver:195:Winner Team:170 Laps:75 Km:110:Race_km");
        var page=new VBox(12,header,label("Race history   ·   "+History.FIRST+"–"+History.LAST,"panelTitle"),races);
        VBox.setVgrow(races,Priority.ALWAYS);
        races.action("View race",event->app.run(()->app.session.formulaOne().load(event.getInteger("Year")),
                season->new F1Views(app,season).race(event,()->app.content(page))));
        app.content(page);
    }

    private HBox circuitBanner(String name,VBox profile) {
        profile.setAlignment(Pos.CENTER_LEFT);
        profile.setMinWidth(0);
        var art=Identity.circuitArt(name);
        var header=row(20,profile,gap(),art);
        art.prefWidthProperty().bind(header.widthProperty().multiply(0.39));
        profile.prefWidthProperty().bind(header.widthProperty().multiply(0.49));
        header.setPadding(new Insets(12,38,12,30));
        header.setMinHeight(225);
        header.setMaxHeight(225);
        header.setStyle("-fx-background-radius:10; -fx-background-color:linear-gradient(to right, #e9e8e0 44%, #d3e2dd);");
        return header;
    }

    private void calendar() {
        var calendar=grid("races",book.rows("races"),"Round:75 Date:114 Race:210 Circuit:255 Laps:65 Km:105:Race_km");
        calendar.col("State",100,r->Objects.toString(r.get("State"),"Imported"));
        if(app.is(models.Role.ADMIN)||app.is(models.Role.RACE_OFFICIAL))
            calendar.action("Approve",r->"Draft".equals(r.get("State")),r->{
                if(app.confirm("Publish "+r.get("Race")+" and lock the results?"))
                    app.commit(()->app.session.formulaOne().approve(book,r.getInteger("id")));
            });
        calendar.action("Open",event->race(event,()->app.content(calendar)));
        app.content(calendar);
    }

    private void race(Document race,Runnable back) {
        var results=grid("entries",book.event("entries",race),
                "Result:75 Driver:195 Team:155 Number:60:No. Grid:65 Laps:65 Time:145:Time_/_reason Penalty:75 Points:80");
        controls(results,"entries",race);
        var allStops=book.event("stops",race);
        String compounds=" Off:156:Tyre_off On:156:Tyre_on";
        var visits=grid("stops",allStops,"Lap:65 Driver:170 Team:140 Stop:65 Milliseconds:130:Duration_(ms)"+compounds);
        controls(visits,"stops",race);
        var page=new VBox(12);
        java.util.function.Consumer<Document> showDriver=entry->{
            String name=entry.getString("Driver"), team=entry.getString("Team");
            var stops=allStops.stream().filter(s->s.get("Driver").equals(name)).toList();
            var log=grid("stops",stops,"Stop:80 Lap:100 Milliseconds:175:Duration_(ms)"+compounds);
            log.table.setPlaceholder(label("No pit stops recorded for this driver","muted"));
            String penalty=entry.get("Penalty")==null?"No time penalty listed":"Time penalty: "+entry.get("Penalty")+" s";
            var profile=new VBox(9,row(12,button("←   Back","secondary",()->app.content(page)),
                    label("PIT STOPS   /   "+race.getString("Date").substring(0,4),"kicker")),
                    label(name,"raceTitle"),label(team+"   ·   "+race.get("Race"),"raceInfo"),
                    label(penalty,"muted"));
            VBox.setVgrow(log,Priority.ALWAYS);
            app.content(new VBox(12,driverBanner(name,team,profile),log));
        };
        results.action("Driver stops",showDriver);
        visits.action("Driver stops",stop->book.event("entries",race).stream()
                .filter(e->e.get("Driver").equals(stop.get("Driver"))).findFirst().ifPresent(showDriver));
        var pane=new TabPane(app.tab("Results",results),app.tab("Pit stops",visits));
        String circuit=race.getString("Circuit");
        var date=LocalDate.parse(race.getString("Date"));
        String round="ROUND %02d   /   %s".formatted(race.get("Round"),DATE.format(date));
        var title=label(race.getString("Race"),"raceTitle");
        title.setWrapText(true);
        var venue=label(circuit,"raceInfo");
        venue.setWrapText(true);
        var conditions=book.rows("races").stream().filter(r->r.get("id").equals(race.get("id"))).findFirst().orElseThrow();
        var weather=label("Weather   ·   "+conditions.getString("Weather"),"raceInfo");
        weather.setTooltip(new Tooltip(conditions.getString("WeatherSource")));
        weather.setWrapText(true);
        var profile=new VBox(8,row(12,button("←   Back","secondary",back),label(round,"kicker")),
                title,row(9,Identity.flag(country(circuit)),venue),label(book.distance(race),"raceInfo"),weather);
        var header=circuitBanner(circuit,profile);
        VBox.setVgrow(pane,Priority.ALWAYS);
        page.getChildren().addAll(header,pane);
        app.content(page);
    }

    private void overview() {
        List<Document> races=book.rows("races");
        if(races.isEmpty()){app.content(button("Open calendar","primary",()->app.go("Calendar")));return;}
        Document featured=races.stream().filter(r->"Singapore Grand Prix".equals(r.get("Race"))).findFirst().orElse(races.getLast());
        var kicker=label("ROUND %02d     /     %s".formatted(featured.get("Round"),"Draft".equals(featured.get("State"))?"DRAFT":"RACE RESULTS"),"kicker");
        String date=DATE.format(LocalDate.parse(featured.getString("Date")));
        if(featured.get("UTC")!=null) date+="   ·   "+featured.get("UTC")+" UTC";
        var open=button("View results    →","primary",()->race(featured,this::overview));
        var title=label(featured.getString("Race"),"raceTitle");
        var circuit=label(featured.getString("Circuit"),"raceInfo");
        var info=new VBox(7,kicker,title,circuit,label(book.distance(featured),"raceInfo"),label(date,"raceInfo"),open);
        VBox.setMargin(open,new Insets(8,0,0,0));
        info.setPadding(new Insets(14,10,14,30));info.setAlignment(Pos.CENTER_LEFT);
        StackPane hero=new StackPane(new RaceArtwork(),info);
        hero.setMinHeight(218);hero.setPrefHeight(225);
        HBox stats=row(0,app.metric("Grands Prix",""+races.size()),
                app.metric("Teams",""+book.rows("teams").size()),app.metric("Season drivers",""+book.rows("drivers").size()),
                app.metric("Race entries",""+book.rows("entries").size()));
        stats.getStyleClass().add("stats");
        VBox schedule=app.panel("Race calendar","Calendar");
        for(var r:races.stream().limit(4).toList()) {
            String day=DATE.format(LocalDate.parse(r.getString("Date")));
            VBox round=new VBox(2,label(day.substring(0,2),"day"),label(day.substring(3,6).toUpperCase(Locale.ROOT),"month"));
            round.setAlignment(Pos.CENTER);round.setMinWidth(34);
            var event=row(10,round,Identity.flag(country(r.getString("Circuit"))),new VBox(4,label(r.getString("Race"),"strong"),label(r.getString("Circuit"),"small")),
                    gap(),label("R%02d".formatted(r.get("Round")),"rank"),label("›","arrow"));
            app.item(schedule,event,()->race(r,this::overview));
        }
        VBox leaders=app.panel("Driver standings","Standings");
        for(var r:book.rows("standings").stream().limit(4).toList()) {
            String color=Identity.color(book.mainTeam(r.getString("Driver")));
            var stripe=new Rectangle(3,28,javafx.scene.paint.Color.web(color));
            var block=row(12,label("%02d".formatted(r.get("Rank")),"rank"),stripe,
                    new VBox(3,label(r.getString("Driver"),"strong"),label(r.getString("Team"),"small")),
                    gap(),label(r.get("Points").toString(),"points"),label("pts","small"));
            app.item(leaders,block,()->app.go("Standings"));
        }
        HBox cards=new HBox(20,schedule,leaders);
        for(VBox box:List.of(schedule,leaders)) {box.setPrefWidth(1);HBox.setHgrow(box,Priority.ALWAYS);}
        var credit=button("Season data adapted from F1DB   ·   CC BY 4.0","link",()->app.message(book.credit()));
        var scroll=new ScrollPane(new VBox(18,hero,stats,cards,credit));
        scroll.setFitToWidth(true);scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        app.content(scroll);
    }
}
