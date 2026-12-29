package controllers;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.geometry.*;
import javafx.scene.*;
import javafx.scene.layout.*;
import javafx.scene.control.*;
import javafx.scene.shape.*;
import javafx.stage.Window;
import java.time.*;
import java.time.format.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;
import models.*;
import services.*;
import static controllers.Widgets.*;
import static models.Role.*;

public final class ShellController {
    @FXML private VBox nav;
    @FXML private Label identity, scope, heading;
    @FXML private ComboBox<Season> years;
    @FXML private Button login;
    @FXML private StackPane page, busy;
    @FXML private BorderPane shell;
    private final ExecutorService worker=Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().factory());
    private MotorsportBackend backend;
    ChampionshipSession session;
    SeasonData data;
    private String section="Overview";
    private final Map<String,Button> links=new LinkedHashMap<>();
    private final Editors edit=new Editors(this);
    static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("dd MMM yyyy",Locale.ENGLISH).withZone(ZoneOffset.UTC);
    static final DateTimeFormatter TIME=DateTimeFormatter.ofPattern("dd MMM yyyy   ·   HH:mm 'UTC'",Locale.ENGLISH).withZone(ZoneOffset.UTC);
    Window window() {return page.getScene().getWindow();}
    boolean live() {return session!=null;}
    boolean is(Role role) {return live() && session.currentUser().roleCode()==role;}

    public void start() {
        Scene scene = page.getScene();
        scene.getRoot().setStyle("-fx-font-family: '" + (System.getProperty("os.name").startsWith("Windows")
                ? "Segoe UI" : "Liberation Sans") + "';");
        Runnable resize=()->{
            shell.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("compact"),
                    scene.getWidth()<1140 || scene.getHeight()<745);
        };
        resize.run();
        scene.widthProperty().addListener(o->resize.run());
        scene.heightProperty().addListener(o->resize.run());
        years.setConverter(display(s -> ""+s.seasonYear()));
        years.setOnAction(e -> {
            var s=years.getValue();
            if (s!=null && data!=null && !s.equals(data.season)) load(s.seasonId());
        });
        load(null);
    }
    public void close() {
        if (session!=null) session.close();
        if (backend!=null) backend.close();
        worker.shutdownNow();
    }
    <T> void run(Callable<T> task,Consumer<T> done) {
        run(task, done, this::message);
    }
    <T> void run(Callable<T> task, Consumer<T> done, Consumer<String> failureMessage) {
        busy.setVisible(true);
        shell.setDisable(true);
        worker.submit(() -> {
            try {
                T result=task.call();
                Platform.runLater(() -> {idle(); done.accept(result);});
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    idle();
                    if (years.getValue()!=null && data!=null && data.season!=null) years.setValue(data.season);
                    boolean expired = ex instanceof ServiceException failure && failure.code()==ErrorCode.AUTHENTICATION && live();
                    if (expired) signOut();
                    failureMessage.accept(ex instanceof ServiceException ? ex.getMessage() : "Unable to load championship data. "+ex.getClass().getSimpleName());
                });
            }
        });
    }
    private void idle() {busy.setVisible(false); shell.setDisable(false);}
    void message(String text) {
        var a=new Alert(Alert.AlertType.INFORMATION,text,ButtonType.OK);
        style(a,window()); a.setTitle("Pitwall"); a.showAndWait();
    }
    boolean confirm(String text) {
        var a=new Alert(Alert.AlertType.CONFIRMATION,text,ButtonType.CANCEL,ButtonType.OK);
        style(a,window()); a.setTitle("Confirm change");
        return a.showAndWait().orElse(ButtonType.CANCEL)==ButtonType.OK;
    }
    void reload() {load(data.season==null?null:data.season.seasonId());}
    private void load(Long id) {
        run(() -> live()?SeasonData.signed(session,id,data.history!=null,data.hasF1):SeasonData.archive(id), this::render);
    }
    private void render(SeasonData result) {
        data=result;
        years.getItems().setAll(data.seasons);
        years.setValue(data.season);
        identity.setText(live()?session.currentUser().username():"F1 archive");
        scope.setText(live()?session.currentUser().roleCode().name().replace('_',' '):"F1DB   ·   CC BY 4.0");
        login.setText(live()?"Sign out":"Sign in to database");
        nav.getChildren().clear(); links.clear();
        if(data.hasF1){
            boolean f1=data.history!=null;
            scope.setText(scope.getText()+(f1?"   ·   F1":"   ·   League"));
            nav.getChildren().add(button(f1?"Switch to league":"Switch to F1","secondary",()->
                run(()->SeasonData.signed(session,null,!f1,true),next->{section="Overview";render(next);})));
        }
        group("CHAMPIONSHIP");
        link("Overview","M1 1H8V8H1Z M12 1H19V8H12Z M1 12H8V19H1Z M12 12H19V19H12Z");
        link("Calendar","M2 4H18V19H2Z M6 1V6 M14 1V6 M2 9H18 M6 13H7 M11 13H12");
        link("Standings","M2 18V10H7V18 M7 18V3H13V18 M13 18V7H18V18 M1 18H19");
        link("Pit analysis","M10 4A7.5 7.5 0 1 0 10.01 4 M8 1H12 M10 1V4 M15 6L18 3 M10 11L13 8");
        group("OPERATIONS");
        link("Teams","M10 1L18 4V10Q18 16 10 20Q2 16 2 10V4Z M6 10L9 13L14 7");
        link(data.history==null?"Personnel":"Drivers","M8 2A4 4 0 1 0 8.01 2 M1 18Q1 12 8 12Q15 12 15 18 M15 3Q21 6 15 9 M16 12Q20 13 20 18");
        if (data.history!=null) link("Personnel","M2 6H18V18H2Z M7 6V2H13V6 M2 11H18 M9 11V13H11V11");
        link("Garage","M2 19V7L10 2L18 7V19Z M6 19V10H14V19 M6 13H14 M6 16H14");
        link("Circuits","M4 1V20 M4 3C10 -1 13 7 19 3V12C13 16 10 8 4 12");
        if (is(ADMIN)&&data.history==null) link("Accounts","M4 9H17V19H4Z M6 9V5A4.5 4.5 0 0 1 15 5V9 M10 13V15");
        go(links.containsKey(section)?section:"Overview");
    }
    private void group(String name) {nav.getChildren().add(label(name,"group"));}
    private void link(String name,String path) {
        var b=button(name,"nav",()->go(name));
        b.setGraphic(icon(path)); b.setMaxWidth(Double.MAX_VALUE);
        links.put(name,b); nav.getChildren().add(b);
    }
    @FXML private void connection() {
        if (live()) {signOut(); return;}
        edit.login();
    }
    void connect(String user,char[] password,boolean setup) {
        run(() -> {
            try {
                if (backend==null) backend=new MotorsportBackend();
                if (setup) backend.initializeAdmin(password.clone());
                var signed=backend.login(user,password);
                try {
                    boolean available=signed.formulaOne().ready();
                    return Map.entry(signed,SeasonData.signed(signed,null,available,available));
                }
                catch (Exception e) {signed.close();throw e;}
            } finally {Arrays.fill(password,'\0');}
        }, result -> {session=result.getKey();section="Overview";render(result.getValue());});
    }
    private void signOut() {
        session.close();session=null;section="Overview";
        page.getChildren().clear(); nav.getChildren().clear();identity.setText("");scope.setText("");
        data=null; years.getItems().clear();load(null);
    }
    void content(Node n) {page.getChildren().setAll(n);}
    void go(String name) {
        section=name; heading.setText(name);
        links.forEach((k,b)->b.getStyleClass().remove("selected"));
        links.get(name).getStyleClass().add("selected");
        if (data.season==null) {
            content(is(ADMIN)?button("Create season","primary",()->edit.season(null)):label("No seasons available","muted"));
            return;
        }
        if (data.history!=null) {new ArchiveViews(this,data.history).open(name);return;}
        switch(name) {
            case "Overview" -> overview();
            case "Calendar" -> calendar();
            case "Standings" -> standings();
            case "Pit analysis" -> pitReport();
            case "Teams" -> teams();
            case "Personnel" -> roster();
            case "Circuits" -> circuits();
            case "Garage" -> garage();
            case "Accounts" -> accounts();
        }
    }

    private void overview() {
        VBox body=new VBox(18);
        Race featured=data.races.stream().filter(r->r.approvedAt()==null).findFirst()
                .orElse(data.races.isEmpty()?null:data.races.getLast());
        if(featured!=null) {
            var circuit=data.venue(featured);
            var kicker=label("ROUND %02d     /     %s".formatted(featured.roundNo(),
                featured.approvedAt()==null?"DRAFT":"FINAL RESULTS"),"kicker");
            Label title=label(featured.raceName(),"raceTitle");
            var details=label(circuit.circuitName()+"   ·   "+featured.scheduledLaps()+" laps","raceInfo");
            var open=button(featured.approvedAt()==null?"View starting grid    →":"View results    →","primary",()->race(featured));
            VBox info=new VBox(8,kicker,title,details,label(TIME.format(featured.startsAt()),"raceInfo"),open);
            info.setPadding(new Insets(15,10,15,30));info.setAlignment(Pos.CENTER_LEFT);
            VBox.setMargin(open,new Insets(12,0,0,0));
            StackPane hero=new StackPane(new RaceArtwork(),info);
            hero.setMinHeight(214);hero.setPrefHeight(225);
            body.getChildren().add(hero);
        }
        long approved=data.races.stream().filter(r -> r.approvedAt()!=null).count();
        HBox stats=row(0, metric("Races approved",approved+" / "+data.races.size()),
                metric("Teams",""+data.teams.size()),metric("Active drivers",""+data.seats.stream()
                .filter(r->r.activeSeat()!=null).count()),metric("Race entries",""+data.starts));
        stats.getStyleClass().add("stats");
        body.getChildren().add(stats);
        VBox schedule=panel("Race calendar","Calendar");
        for(var race:data.races) {
            VBox round=new VBox(2,label(DATE.format(race.startsAt()).substring(0,2),"day"),
                    label(DATE.format(race.startsAt()).substring(3,6).toUpperCase(Locale.ROOT),"month"));
            round.setAlignment(Pos.CENTER);round.setMinWidth(34);
            var badge=status(race);
            badge.setMinWidth(Region.USE_PREF_SIZE);
            var block=row(10,round,new VBox(4,label(race.raceName(),"strong"),label(data.venue(race).circuitName(),"small")),
                    gap(),badge,label("›","arrow"));
            item(schedule,block,()->race(race));
        }
        if(data.races.isEmpty())schedule.getChildren().add(label("No scheduled races","muted"));
        VBox leaders=panel("Driver standings","Standings");
        for(var d:data.drivers.stream().limit(4).toList()) {
            var rank=label("%02d".formatted(d.rank()),"rank");
            Rectangle color=new Rectangle(3,28,javafx.scene.paint.Color.web(
                    Identity.color(d.teamName())));
            var block=row(12,rank,color,new VBox(3,label(d.driverName(),"strong"),label(d.teamName(),"small")),
                    gap(),label(d.points()+"","points"),label("pts","small"));
            item(leaders,block,()->go("Standings"));
        }
        if(data.drivers.isEmpty()) leaders.getChildren().add(label("No approved results","muted"));
        HBox cards=new HBox(20,schedule,leaders);
        for(VBox box:List.of(schedule,leaders)) {box.setPrefWidth(1); HBox.setHgrow(box,Priority.ALWAYS);}
        body.getChildren().add(cards);
        var scroll=new ScrollPane(body);scroll.setFitToWidth(true);scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        content(scroll);
    }
    VBox metric(String name,String value) {
        var box=new VBox(3,label(name,"muted"),label(value,"stat"));
        box.getStyleClass().add("metric");box.setPrefWidth(1);HBox.setHgrow(box,Priority.ALWAYS);return box;
    }
    private Label status(Race race) {
        return race.approvedAt()==null?label("Draft","draft"):label("Approved","approved");
    }
    VBox panel(String name,String target) {
        var title=row(8,label(name,"panelTitle"),gap(),button("View all   →","link",()->go(target)));
        title.getStyleClass().add("panelHeader");
        VBox panel=new VBox(title);panel.getStyleClass().add("panel");return panel;
    }
    void item(VBox panel,HBox block,Runnable open) {
        block.getStyleClass().add("item");block.setOnMouseClicked(e->open.run());panel.getChildren().add(block);
    }
    Tab tab(String name,Node content) {
        Tab t=new Tab(name,content); t.setClosable(false); return t;
    }
    void tabs(Tab... pages) {content(new TabPane(pages));}
    private void standings() {
        var drivers=new Grid<>(data.drivers,"drivers").col("Rank",85, DriverStanding::rank)
                .col("Driver",200,DriverStanding::driverName).col("Team",205,DriverStanding::teamName)
                .col("Starts",95,DriverStanding::starts).col("Wins",90,DriverStanding::wins).col("Points",95,DriverStanding::points);
        var teams=new Grid<>(data.constructors,"teams").col("Rank",85, TeamStanding::rank)
                .col("Team",260,TeamStanding::teamName).col("Starts",100,TeamStanding::starts)
                .col("Wins",100,TeamStanding::wins).col("Points",100,TeamStanding::points);
        tabs(tab("Drivers",drivers),tab("Teams",teams));
    }
    private void pitReport() {
        VBox pane=new VBox(18);
        HBox controls=row(10,label("MongoDB   /   Approved races","muted"),gap());
        if (is(ADMIN)) controls.getChildren().add(button("Refresh from Oracle","primary",()->{
            if(confirm("Publish a new snapshot for all seasons?")) run(()->session.reports().refreshAnalytics(),t->pitReport());
        }));
        pane.getChildren().add(controls); content(pane);
        Consumer<List<PitPerformance>> show=rows->{
            if(!rows.isEmpty() && live())controls.getChildren().set(0,label("Snapshot   ·   "+TIME.format(rows.getFirst().refreshedAt()),"muted"));
            var grid=new Grid<>(rows,"teams").col("Team",250,PitPerformance::teamName)
                    .col("Stops",100,PitPerformance::stopCount).col("Mean (ms)",145,PitPerformance::averageMs)
                    .col("Fastest (ms)",145,PitPerformance::fastestMs);
            pane.getChildren().add(grid);VBox.setVgrow(grid,Priority.ALWAYS);
        };
        run(()->session.reports().pitPerformance(data.season.seasonId()),show);
    }
    @FunctionalInterface interface Write {void save() throws Exception;}
    void commit(Write change) {run(()->{change.save();return true;},ok->reload());}
    void remove(String name, Write change) {
        if(confirm("Delete "+name+"? This cannot be undone."))commit(change);
    }
    private <T> void crud(Grid<T> grid,String entity,Consumer<T> editor,Function<T,Write> remove) {
        grid.action("Edit", editor).action("Delete",x-> remove("this "+entity,remove.apply(x)));
        grid.add("+ Add "+entity,()->editor.accept(null));
    }
    private void teams() {
        var grid=new Grid<>(data.teams,"teams").col("Code",85,Team::teamCode).col("Team",230,Team::teamName)
                .col("Country",180,Team::country).col("Active drivers",135,t->data.seats.stream()
                        .filter(s->s.teamId().equals(t.teamId()) && s.activeSeat()!=null).count())
                .col("Cars",100,t->data.cars.stream().filter(c->c.teamId().equals(t.teamId())).count());
        if(is(ADMIN))crud(grid,"team",edit::team,t->()->session.catalog().deleteTeam(t.teamId()));
        content(grid);
    }
    private void circuits() {
        var grid=new Grid<>(data.circuits,"circuits").col("Code",80,Circuit::circuitCode).col("Circuit",215,Circuit::circuitName)
                .col("City",155,Circuit::city).col("Country",140,Circuit::country).col("Length (m)",110,Circuit::lengthM);
        if(is(ADMIN))crud(grid,"circuit",edit::circuit,t->()->session.catalog().deleteCircuit(t.circuitId()));
        content(grid);
    }
    private String employer(Personnel p) {
        return data.team(switch (p) {
            case Driver d -> data.owner(d.personnelId());
            case Engineer e -> e.teamId();
            case Mechanic m -> m.teamId();
        });
    }
    private void roster() {
        var grid=new Grid<>(data.people,"personnel").col("Name",165,p->p.firstName()+" "+p.lastName())
                .col("Role",100,p->p.getClass().getSimpleName()).col("Team",175,this::employer)
                .col("Assignment",160,p->switch(p) {
                    case Driver d -> "#"+d.racingNumber()+"   "+d.licenceNo();
                    case Engineer e -> e.specialty();
                    case Mechanic m -> m.qualification();
                }).col("Email",200,Personnel::email);
        grid.action("Details",p->message(p.firstName()+" "+p.lastName()+"\n"+p.email()+"\n"+String.join("\n",p.phones())
                +(p instanceof Engineer e && e.supervisorId()!=null?"\nSupervisor: "+data.name(e.supervisorId()):"")));
        if(live()&&!is(RACE_OFFICIAL)) {
            grid.action("Edit",p->edit.person(p));
            grid.action("Delete",p->{
                if(p instanceof Driver && !is(ADMIN)) {message("Only administrators can change driver records.");return;}
                remove(data.name(p.personnelId()),()->session.roster().deletePersonnel(p.personnelId()));
            });
            grid.add("+ Add person",()->edit.person(null));
        }
        var seats=new Grid<>(data.seats,"registrations").col("Driver",200,s->data.name(s.driverId()))
                .col("Team",200,s->data.team(s.teamId())).col("Seat",120,s->Objects.toString(s.activeSeat(),"Inactive"));
        if(is(ADMIN))crud(seats,"registration",edit::seat,s->()->session.roster().deleteRegistration(s.seasonId(),s.driverId()));
        tabs(tab("Personnel",grid),tab("Driver registrations",seats));
    }
    private void garage() {
        var cars=new Grid<>(data.cars,"cars").col("Chassis",160,Car::chassisNo)
                .col("Model",220,Car::modelName).col("Team",220,c->data.team(c.teamId()));
        if(is(RACE_OFFICIAL)){content(cars);return;}
        cars.action("History",this::history);
        var parts=new Grid<>(data.parts,"components").col("Serial",180,Component::serialNo)
                .col("Component",200,Component::partType).col("Team",210,c->data.team(c.teamId()));
        if(live()) {
            crud(cars,"car",edit::car,c->()->session.garage().deleteCar(c.carId()));
            crud(parts,"component",edit::part,c->()->session.garage().deleteComponent(c.componentId()));
        }
        tabs(tab("Cars",cars),tab("Components",parts));
    }
    private void history(Car car) {
        run(()->Map.entry(session.garage().listMaintenance(car.carId()),session.garage().listInstallations(car.carId())),
                result->history(car,result.getKey(),result.getValue()));
    }
    private void history(Car car,List<MaintenanceRecord> work,List<ComponentInstallation> fittings) {
        var jobs=new Grid<>(work,"jobs").col("Date",155,j->DATE.format(j.performedAt()))
                .col("Mechanic",175,j->data.name(j.mechanicId())).col("Work",310,MaintenanceRecord::workSummary);
        var parts=new Grid<>(fittings,"installations").col("Component",230,i->data.parts.stream()
                .filter(p->p.componentId().equals(i.componentId())).map(p->p.serialNo()+" · "+p.partType()).findFirst().orElse("—"))
                .col("Installed",185,i->TIME.format(i.installedAt()))
                .col("Removed",185,i->i.removedAt()==null?"Fitted":TIME.format(i.removedAt()));
        if(live()) {
            crud(jobs,"job",j->edit.job(car,j),j->()->session.garage().deleteMaintenance(j.maintenanceId()));
            crud(parts,"installation",i->edit.fit(car,i),i->()->session.garage().deleteInstallation(i.installationId()));
        }
        detail(car.chassisNo()+"   /   "+car.modelName(),this::garage,new TabPane(tab("Maintenance",jobs),tab("Installations",parts)));
    }
    void detail(String title,Runnable back,Region child) {
        VBox box=new VBox(14,row(14,button("←   Back","secondary",back),label(title,"panelTitle")),child);
        VBox.setVgrow(child,Priority.ALWAYS);content(box);
    }
    private void calendar() {
        var races=new Grid<>(data.races,"races").col("Round",80,Race::roundNo).col("Race",210,Race::raceName)
                .col("Circuit",170,r->data.venue(r).circuitName()).col("Start",190,r->TIME.format(r.startsAt()))
                .col("Status",110,r->r.approvedAt()==null?"Draft":"Approved");
        races.action("Open",this::race);
        if(live()&&!is(TEAM_MANAGER))races.add("+ Add race",()->edit.race(null));
        if(is(ADMIN)) {
            var seasons=new Grid<>(data.seasons,"seasons").col("Year",200,Season::seasonYear).col("ID",120,Season::seasonId);
            crud(seasons,"season",edit::season,s->()->session.catalog().deleteSeason(s.seasonId()));
            tabs(tab("Races",races),tab("Seasons",seasons));
        } else content(races);
    }
    private void race(Race race) {
        run(()->session.races().loadRace(race.raceId()),this::sheet);
    }
    private void sheet(RaceSheet sheet) {
        Race r=sheet.race();
        var grid=new Grid<>(sheet.entries(),"entries").col("Grid",65,RaceParticipation::gridPosition)
                .col("Driver",155,e->data.name(e.driverId())).col("Team",170,e->data.team(data.owner(e.driverId())))
                .col("Car",95,e->data.cars.stream().filter(c->c.carId().equals(e.carId())).map(Car::chassisNo).findFirst().orElse("—"))
                .col("Status",110,RaceParticipation::resultStatus).col("Place",75,RaceParticipation::finishPosition)
                .col("Laps",70,RaceParticipation::lapsCompleted).col("Time (ms)",110,RaceParticipation::elapsedMs);
        grid.action("Incidents",e->incidents(r,e.driverId()));
        HBox toolbar=row(12,status(r),label(TIME.format(r.startsAt())+"   /   "+r.scheduledLaps()+" laps","muted"),gap());
        if(live() && r.approvedAt()==null && !is(TEAM_MANAGER)) {
            toolbar.getChildren().addAll(button("Delete draft","danger",()->remove(r.raceName(),
                    ()->session.races().deleteRace(r.raceId(),r.revision()))),button("Edit grid","primary",()->edit.race(sheet)));
            if(is(RACE_OFFICIAL))toolbar.getChildren().add(button("Approve","primary",()->{
                if(confirm("Certify the final classification? Approval permanently locks this race."))
                    commit(()->session.races().approveResults(r.raceId(),r.revision()));
            }));
        }
        grid.getChildren().add(0,toolbar);
        detail(r.raceName(),this::calendar,grid);
    }
    private void incidents(Race race,Long driver) {
        long id=race.raceId();
        run(()->Map.entry(session.races().listPitStops(id,driver),session.races().listPenalties(id,driver)),
                result->incidents(race,driver,result.getKey(),result.getValue()));
    }
    private void incidents(Race r,Long driver,List<PitStop> visits,List<Penalty> sanctions) {
        var stops=new Grid<>(visits,"pit stops").col("Stop",90,PitStop::stopNo).col("Lap",90,PitStop::lapNo)
                .col("Stopped at",220,s->s.stoppedAt().toString()).col("Duration (ms)",145,PitStop::durationMs);
        var penalties=new Grid<>(sanctions,"penalties").col("Issued",195,p->p.issuedAt().toString())
                .col("Reason",270,Penalty::reason).col("Seconds",110,Penalty::secondsAdded);
        if(live() && r.approvedAt()==null) {
            crud(stops,"stop",s->edit.stop(r,driver,s),s->()->session.races().deletePitStop(r.raceId(),driver,s.stopNo(),r.revision()));
            if(is(RACE_OFFICIAL))crud(penalties,"penalty",p->edit.penalty(r,driver,p),
                    p->()->session.races().deletePenalty(p.penaltyId(),r.revision()));
        }
        detail(data.name(driver)+"   /   "+r.raceName(),()->race(r),new TabPane(tab("Pit stops",stops),tab("Penalties",penalties)));
    }
    private void accounts() {
        run(()->session.accounts().listAccounts(),users->{
            var accounts=new Grid<>(users,"accounts").col("Username",195,UserAccount::username).col("Role",160,UserAccount::roleCode)
                    .col("Team",180,u->data.team(u.teamId())).col("Status",120,u->u.enabled()?"Enabled":"Disabled");
            accounts.action("Password",edit::account).action("Enable / disable",u->{
                if(confirm((u.enabled()?"Disable ":"Enable ")+u.username()+"?"))
                    commit(()->session.accounts().setEnabled(u.accountId(),!u.enabled()));
            });
            accounts.add("+ Account",()->edit.account(null));content(accounts);
        });
    }
}
