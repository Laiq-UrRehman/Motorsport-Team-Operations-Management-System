package controllers;

import java.time.*;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.function.*;
import javafx.collections.FXCollections;
import javafx.event.ActionEvent;
import javafx.geometry.*;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Window;
import models.*;
import static controllers.Widgets.*;
import static models.Role.*;

final class Editors {
    private final ShellController app;
    Editors(ShellController app) {this.app=app;}
    private SeasonData d() {return app.data;}

    private final class Form {
        final Dialog<ButtonType> dialog=new Dialog<>();
        final GridPane fields=new GridPane();
        final Label error=label("","error");
        int index;
        boolean saving;
        Form(String name) {this(name,app.window());}
        Form(String name,Window owner) {
            style(dialog,owner); dialog.setTitle(name);dialog.setResizable(true);
            fields.setVgap(10); fields.setHgap(14);
            error.setWrapText(true);
            VBox body=new VBox(14,label(name,"panelTitle"),fields,error);
            body.setPadding(new Insets(10));
            var scroll=new ScrollPane(body);scroll.setFitToWidth(true);
            scroll.setPrefViewportHeight(Math.min(575,Math.max(210,owner.getHeight()-140)));
            scroll.setPrefViewportWidth(490);
            dialog.getDialogPane().setContent(scroll);
        }
        <T extends Node> T field(String name,T node) {
            fields.add(label(name,"muted"),0,index);fields.add(node,1,index++);
            if(node instanceof Control c){c.setPrefWidth(285);c.setMaxWidth(Double.MAX_VALUE);}
            return node;
        }
        TextField text(String name,Object initial) {return field(name,new TextField(Objects.toString(initial,"")));}
        PasswordField password(){return field("Password",new PasswordField());}
        TextField time(String name,Instant value) {
            var t=text(name,value);t.setPromptText("YYYY-MM-DD HH:mm (UTC)");return t;
        }
        <T> ComboBox<T> pick(String label,List<T> options,Function<T,String> desc,T selected) {
            var input=new ComboBox<>(FXCollections.observableArrayList(options));
            input.setConverter(display(desc));input.setValue(selected);input.setPromptText("Select…");
            return field(label,input);
        }
        ComboBox<Long> teams(Long id) {
            var teams=d().teams.stream().map(Team::teamId).toList();
            var input=pick("Team",teams,d()::team,app.is(TEAM_MANAGER)?app.session.currentUser().teamId():id);
            input.setDisable(id!=null||app.is(TEAM_MANAGER));return input;
        }
        void save(Supplier<ShellController.Write> operation) {
            dialog.setOnCloseRequest(event->{if(saving)event.consume();});
            show("Save",()->{
                var write=operation.get();
                saving=true;
                error.setText("Saving…");
                dialog.getDialogPane().setDisable(true);
                app.run(()->{write.save();return true;}, success->{
                    saving=false;
                    dialog.close();
                    app.reload();
                }, reason->{
                    saving=false;
                    dialog.getDialogPane().setDisable(false);
                    if (!app.live()) {dialog.close();app.message(reason);}
                    else {error.setText(reason);error.requestFocus();}
                });
            });
        }
        void show(String submit,Runnable action) {
            var ok=new ButtonType(submit,ButtonBar.ButtonData.OK_DONE);
            dialog.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL,ok);
            var button=dialog.getDialogPane().lookupButton(ok);button.getStyleClass().add("primary");
            button.addEventFilter(ActionEvent.ACTION,e->{
                try {action.run(); if(saving)e.consume();}
                catch (NumberFormatException ex) {error.setText("Check numeric fields.");e.consume();}
                catch (DateTimeParseException ex) {error.setText("Use UTC time, for example 2026-09-08 13:00.");e.consume();}
                catch (IllegalArgumentException ex) {error.setText(ex.getMessage());e.consume();}
            });
            dialog.showAndWait();
        }
    }

    private static String required(TextField input) {
        if(input.getText().isBlank())throw new IllegalArgumentException("Complete all required fields.");
        return input.getText().strip();
    }
    private static <T> T selected(ComboBox<T> input) {
        if(input.getValue()==null)throw new IllegalArgumentException("Select a value for each required list.");
        return input.getValue();
    }
    private static int number(TextField input) {return Integer.parseInt(required(input));}
    private static Instant instant(TextField input) {
        String s=required(input).replace(' ','T');
        try {return Instant.parse(s);}catch(DateTimeParseException ex){return LocalDateTime.parse(s).toInstant(ZoneOffset.UTC);}
    }
    void login() {
        var f=new Form("Live database");
        var user=f.text("Username","");
        var password=f.password();
        var setup=f.field("First use",new CheckBox("Initialize league.admin"));
        setup.setOnAction(e->{user.setDisable(setup.isSelected());user.setText(setup.isSelected()?"league.admin":"");});
        var hint=label("Live mode uses the configured Oracle database. First use requires a new password of 12–256 characters. The historical archive stays available without signing in. Live mode uses separate league records.","muted");
        hint.setWrapText(true);hint.setMaxWidth(408);
        f.fields.add(hint,0,f.index,2,1);
        f.show("Connect",()->{
            String name=required(user);
            if(password.getText().isEmpty())throw new IllegalArgumentException("Enter your password.");
            app.connect(name,password.getText().toCharArray(),setup.isSelected());
        });
        password.clear();
    }
    void season(Season old) {
        var f=new Form("Season");var year=f.text("Year",old==null?null:old.seasonYear());
        f.save(()->{
            Season value=new Season(old==null?null:old.seasonId(),number(year));
            return ()->app.session.catalog().saveSeason(value);
        });
    }
    void team(Team old) {
        var f=new Form("Team");
        var code=f.text("Code",old==null?null:old.teamCode());
        var name=f.text("Name",old==null?null:old.teamName());
        var country=f.text("Country",old==null?null:old.country());
        f.save(()->{
            Team value=new Team(old==null?null:old.teamId(),required(code),required(name),required(country));
            return ()->app.session.catalog().saveTeam(value);
        });
    }
    void circuit(Circuit old) {
        var f=new Form("Circuit");
        var code=f.text("Code",old==null?null:old.circuitCode());
        var name=f.text("Name",old==null?null:old.circuitName());
        var city=f.text("City",old==null?null:old.city());
        var country=f.text("Country",old==null?null:old.country());
        var length=f.text("Length (m)",old==null?null:old.lengthM());
        f.save(()->{
            var value=new Circuit(old==null?null:old.circuitId(),required(code),required(name),required(city),required(country),number(length));
            return ()->app.session.catalog().saveCircuit(value);
        });
    }
    void car(Car old) {
        var f=new Form("Car");var team=f.teams(old==null?null:old.teamId());
        var chassis=f.text("Chassis",old==null?null:old.chassisNo());
        var model=f.text("Model",old==null?null:old.modelName());
        f.save(()->{
            Car value=new Car(old==null?null:old.carId(),selected(team),required(chassis),required(model));
            return ()->app.session.garage().saveCar(value);
        });
    }
    void part(Component old) {
        var f=new Form("Component");var team=f.teams(old==null?null:old.teamId());
        var serial=f.text("Serial",old==null?null:old.serialNo());
        var type=f.text("Part type",old==null?null:old.partType());
        f.save(()->{
            var value=new Component(old==null?null:old.componentId(),selected(team),required(serial),required(type));
            return ()->app.session.garage().saveComponent(value);
        });
    }
    void job(Car car,MaintenanceRecord old) {
        var f=new Form("Maintenance   /   "+car.chassisNo());
        var mechanics=d().people.stream().filter(p->p instanceof Mechanic m && m.teamId().equals(car.teamId())).map(Personnel::personnelId).toList();
        var mechanic=f.pick("Mechanic",mechanics,d()::name,old==null?null:old.mechanicId());
        var at=f.time("Performed",old==null?null:old.performedAt());
        var job=f.text("Work summary",old==null?null:old.workSummary());
        f.save(()->{
            var value=new MaintenanceRecord(old==null?null:old.maintenanceId(),car.carId(),selected(mechanic),instant(at),required(job));
            return ()->app.session.garage().saveMaintenance(value);
        });
    }
    void fit(Car car,ComponentInstallation old) {
        var f=new Form("Installation   /   "+car.chassisNo());
        var parts=d().parts.stream().filter(p->p.teamId().equals(car.teamId())).toList();
        var part=f.pick("Component",parts,p->p.serialNo()+" · "+p.partType(),
                parts.stream().filter(p->old!=null&&p.componentId().equals(old.componentId())).findFirst().orElse(null));
        part.setDisable(old!=null);
        var from=f.time("Installed",old==null?null:old.installedAt());
        var to=f.time("Removed (optional)",old==null?null:old.removedAt());
        f.save(()->{
            var value=new ComponentInstallation(old==null?null:old.installationId(),selected(part).componentId(),car.carId(),
                    instant(from),to.getText().isBlank()?null:instant(to));
            return ()->app.session.garage().saveInstallation(value);
        });
    }
    void person(Personnel old) {
        if(old instanceof Driver && !app.is(ADMIN)){app.message("Only administrators can edit drivers.");return;}
        var f=new Form("Personnel");
        var kinds=app.is(ADMIN)?List.of("Driver","Mechanic","Engineer"):List.of("Mechanic","Engineer");
        var kind=f.pick("Position",kinds,String::toString,old==null?kinds.getFirst():old.getClass().getSimpleName());
        kind.setDisable(old!=null);
        var first=f.text("First name",old==null?null:old.firstName());
        var last=f.text("Last name",old==null?null:old.lastName());
        var email=f.text("Email",old==null?null:old.email());
        var phones=f.text("Phones (optional)",old==null?null:String.join(", ",old.phones()));
        phones.setPromptText("+ numbers, separated by commas");
        Long current=null;
        if(old instanceof Engineer e)current=e.teamId();
        if(old instanceof Mechanic m)current=m.teamId();
        var team=f.teams(current);
        var detail=f.text("Role detail",switch(old){
            case Engineer e->e.specialty();case Driver dr->dr.licenceNo();case Mechanic m->m.qualification();case null->"";});
        var racing=f.text("Racing number",old instanceof Driver dr?dr.racingNumber():null);
        var supervisor=f.pick("Supervisor",List.<Long>of(),n->n==0?"None":d().name(n),null);
        Runnable sync=()->{
            boolean driver=kind.getValue().equals("Driver");
            racing.setDisable(!driver);
            team.setDisable(driver||old!=null||app.is(TEAM_MANAGER));
            supervisor.setDisable(!kind.getValue().equals("Engineer"));
            detail.setPromptText(driver?"Licence number":kind.getValue().equals("Engineer")?"Specialty":"Qualification");
            supervisor.getItems().clear();
            supervisor.setPromptText("None");
            supervisor.getItems().add(0L);
            for(Personnel p:d().people)if(p instanceof Engineer e && e.teamId().equals(team.getValue()) && p!=old)
                supervisor.getItems().add(p.personnelId());
        };
        sync.run();team.setOnAction(e->sync.run());kind.setOnAction(e->sync.run());
        if(old instanceof Engineer e)supervisor.setValue(e.supervisorId());
        f.save(()->{
            Long id=old==null?null:old.personnelId();
            String a=required(first),b=required(last),mail=required(email),extra=required(detail);
            var numbers=Arrays.stream(phones.getText().split(",")).map(String::strip).filter(n->!n.isEmpty()).toList();
            Personnel value=switch(selected(kind)) {
                case "Driver"->new Driver(id,a,b,mail,numbers,extra,number(racing));
                case "Engineer"->new Engineer(id,a,b,mail,numbers,selected(team),extra,Objects.equals(0L,supervisor.getValue())?null:supervisor.getValue());
                default->new Mechanic(id,a,b,mail,numbers,selected(team),extra);
            };
            return ()->app.session.roster().savePersonnel(value);
        });
    }
    void seat(DriverRegistration old) {
        var f=new Form("Driver registration");
        var ids=d().people.stream().filter(p->p instanceof Driver).map(Personnel::personnelId).toList();
        var driver=f.pick("Driver",ids,d()::name,old==null?null:old.driverId());driver.setDisable(old!=null);
        var team=f.teams(old==null?null:old.teamId());
        var seat=f.pick("Seat",List.of(0,1,2),n->n==0?"Inactive":"Seat "+n,old==null||old.activeSeat()==null?0:old.activeSeat());
        f.save(()->{
            var value=new DriverRegistration(d().season.seasonId(),selected(driver),selected(team),selected(seat)==0?null:selected(seat));
            return ()->app.session.roster().saveRegistration(value);
        });
    }
    void account(UserAccount old) {
        var f=new Form(old==null?"New account":"Reset password");
        var name=f.text("Username",old==null?null:old.username());name.setDisable(old!=null);
        var role=f.pick("Role",List.of(Role.values()),Role::name,old==null?TEAM_MANAGER:old.roleCode());
        role.setDisable(old!=null);
        var team=f.teams(old==null?null:old.teamId());
        team.setDisable(old!=null);role.setOnAction(e->team.setDisable(role.getValue()!=TEAM_MANAGER));
        var password=f.password();
        f.save(()->{
            UserAccount account=new UserAccount(null,required(name),selected(role),selected(role)==TEAM_MANAGER?selected(team):null,true);
            char[] secret=password.getText().toCharArray();
            return ()->{
                if(old==null)app.session.accounts().createAccount(account,secret);
                else app.session.accounts().resetPassword(old.accountId(),secret);
            };
        });
        password.clear();
    }
    void stop(Race race,long driver,PitStop old) {
        var f=new Form("Pit stop   /   "+d().name(driver));
        var no=f.text("Stop number",old==null?null:old.stopNo());no.setDisable(old!=null);
        var lap=f.text("Lap",old==null?null:old.lapNo());
        var at=f.time("Stopped",old==null?null:old.stoppedAt());
        var ms=f.text("Duration (ms)",old==null?null:old.durationMs());
        f.save(()->{
            var value=new PitStop(race.raceId(),driver,number(no),number(lap),instant(at),number(ms));
            return ()->app.session.races().savePitStop(value,race.revision());
        });
    }
    void penalty(Race race,long driver,Penalty old) {
        var f=new Form("Penalty   /   "+d().name(driver));
        var at=f.time("Issued",old==null?null:old.issuedAt());
        var reason=f.text("Reason",old==null?null:old.reason());
        var seconds=f.text("Seconds added",old==null?null:old.secondsAdded());
        f.save(()->{
            var value=new Penalty(old==null?null:old.penaltyId(),race.raceId(),driver,instant(at),required(reason),number(seconds));
            return ()->app.session.races().savePenalty(value,race.revision());
        });
    }
    void race(RaceSheet sheet) {
        Race r=sheet==null?null:sheet.race();
        var f=new Form("Race draft   /   "+d().season.seasonYear());
        var name=f.text("Race name",r==null?null:r.raceName());
        var round=f.text("Round",r==null?null:r.roundNo());
        var track=f.pick("Circuit",d().circuits,Circuit::circuitName,r==null?null:d().venue(r));
        var start=f.time("Start",r==null?null:r.startsAt());
        var laps=f.text("Laps",r==null?null:r.scheduledLaps());
        var entries=new ListView<RaceParticipation>();
        entries.setPrefHeight(148);
        if(sheet!=null)entries.getItems().addAll(sheet.entries());
        entries.setCellFactory(list->new ListCell<>(){
            @Override protected void updateItem(RaceParticipation e,boolean empty) {
                super.updateItem(e,empty);
                setText(empty?null:e.gridPosition()+"   "+d().name(e.driverId())+"   ·   "+e.resultStatus()
                        +(e.finishPosition()==null?"":"   P"+e.finishPosition()));
            }
        });
        f.field("Starting grid",entries);
        var sel=entries.getSelectionModel();
        var change=button("Edit","secondary",()->entry(f,entries,r,sel.getSelectedItem()));
        var remove=button("Remove","danger",()->entries.getItems().remove(sel.getSelectedItem()));
        change.disableProperty().bind(sel.selectedItemProperty().isNull());
        remove.disableProperty().bind(sel.selectedItemProperty().isNull());
        f.field("",row(8,button("Add","secondary",()->entry(f,entries,r,null)),change,remove));
        f.save(()->{
            var header=new Race(r==null?null:r.raceId(),d().season.seasonId(),selected(track).circuitId(),number(round),
                    required(name),instant(start),number(laps),r==null?1:r.revision(),null,null);
            var value=new RaceSheet(header,entries.getItems());
            return ()->app.session.races().saveRace(value);
        });
    }
    private void entry(Form parent,ListView<RaceParticipation> list,Race race,RaceParticipation old) {
        var f=new Form("Grid entry",parent.dialog.getDialogPane().getScene().getWindow());
        var drivers=d().seats.stream().filter(s->s.activeSeat()!=null||old!=null&&s.driverId().equals(old.driverId()))
                .map(DriverRegistration::driverId).toList();
        var driver=f.pick("Driver",drivers,d()::name,old==null?null:old.driverId());driver.setDisable(old!=null);
        var car=f.pick("Car",List.<Car>of(),Car::chassisNo,null);
        Runnable filter=()->car.getItems().setAll(d().cars.stream().filter(c->c.teamId().equals(d().owner(driver.getValue()))).toList());
        driver.setOnAction(e->{car.setValue(null);filter.run();});filter.run();
        if(old!=null)car.setValue(car.getItems().stream().filter(c->c.carId().equals(old.carId())).findFirst().orElse(null));
        var grid=f.text("Starting position",old==null?null:old.gridPosition());
        var status=f.pick("Status",List.of(ResultStatus.values()),ResultStatus::name,old==null?ResultStatus.PENDING:old.resultStatus());
        var place=f.text("Finish position",old==null?null:old.finishPosition());
        var laps=f.text("Laps completed",old==null?0:old.lapsCompleted());
        var ms=f.text("Elapsed (ms)",old==null?null:old.elapsedMs());
        place.disableProperty().bind(status.valueProperty().isNotEqualTo(ResultStatus.CLASSIFIED));
        laps.disableProperty().bind(status.valueProperty().isEqualTo(ResultStatus.PENDING));
        ms.disableProperty().bind(laps.disableProperty());
        f.show("Apply",()->{
            if(old==null && list.getItems().stream().anyMatch(e->e.driverId().equals(selected(driver))))
                throw new IllegalArgumentException("Driver already on the grid.");
            var result=new RaceParticipation(race==null?null:race.raceId(),selected(driver),selected(car).carId(),
                    number(grid),selected(status),place.isDisabled()?null:number(place),laps.isDisabled()?0:number(laps),
                    ms.isDisabled()||ms.getText().isBlank()?null:Long.valueOf(required(ms)));
            if(old==null)list.getItems().add(result);else list.getItems().set(list.getItems().indexOf(old),result);
            list.getItems().sort(Comparator.comparingInt(RaceParticipation::gridPosition));
        });
    }
}
