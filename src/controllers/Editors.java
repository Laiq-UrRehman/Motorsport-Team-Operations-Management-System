package controllers;
import javafx.collections.FXCollections;

import org.bson.Document;
import services.History;
import services.F1Records;
import java.util.*;
import java.util.function.*;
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
        <T> ComboBox<T> pick(String label,List<T> options,Function<T,String> desc,T selected) {
            var input=new ComboBox<>(FXCollections.observableArrayList(options));
            input.setConverter(display(desc));input.setValue(selected);input.setPromptText("Select…");
            return field(label,input);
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
    void login() {
        var f=new Form("Sign in to Pitwall");
        var user=f.text("Username","");
        var password=f.password();
        var setup=f.field("First use",new CheckBox("Initialize league.admin"));
        setup.setOnAction(e->{user.setDisable(setup.isSelected());user.setText(setup.isSelected()?"league.admin":"");});
        var hint=label("Use your Pitwall account. Only select first use when setting up a new database. New passwords require 12–256 characters.","muted");
        hint.setWrapText(true);hint.setMaxWidth(408);
        f.fields.add(hint,0,f.index,2,1);
        f.show("Connect",()->{
            String name=required(user);
            if(password.getText().isEmpty())throw new IllegalArgumentException("Enter your password.");
            app.connect(name,password.getText().toCharArray(),setup.isSelected());
        });
        password.clear();
    }
    void record(History book,String table,Document old,Document race){
        boolean add=old==null;
        int index=add?-1:java.util.stream.IntStream.range(0,book.rows(table).size())
            .filter(i->book.rows(table).get(i)==old).findFirst().orElseThrow();
        var f=new Form((add?"Add ":"Edit ")+table+" · "+book.year);
        var inputs=new LinkedHashMap<String,Supplier<String>>();
        var owner=book.assignment(app.session.currentUser().accountId());
        boolean manager=app.is(TEAM_MANAGER);
        for(String key:F1Records.fields(table,add)){
            String initial=old==null?null:Objects.toString(old.get(key),null);
            if(key.equals("Engine")&&table.equals("teams")&&!add)
                initial=book.rows("cars").stream().filter(c->c.get("Team").equals(old.get("Team")))
                    .map(c->c.getString("Engine")).filter(Objects::nonNull).findFirst().orElse("");
            List<String> choices=switch(key){
                case "Off","On"->F1Records.TYRES;
                case "Role"->List.of("Engineer","Mechanic");
                case "Driver"->table.equals("drivers")?null:(table.equals("stops")?book.event("entries",race):book.rows("drivers"))
                    .stream().map(d->d.getString("Driver")).sorted().toList();
                case "Team"->table.equals("teams")?null:book.rows("teams").stream().map(d->d.getString("Team"))
                    .filter(t->!manager||t.equals(owner)).toList();
                case "Circuit"->table.equals("circuits")?null:book.rows("circuits").stream().map(d->d.getString("Circuit")).sorted().toList();
                case "Car","Serial"->(key.equals("Car")&&table.equals("fleet")||key.equals("Serial")&&table.equals("components"))?null:
                    book.rows(key.equals("Car")?"fleet":"components").stream().filter(d->!manager||d.get("Team").equals(owner))
                        .map(d->d.getString(key)).sorted().toList();
                case "Lead","Engineer","Mechanic"->book.rows("crew").stream()
                    .filter(d->d.get("Role").equals(key.equals("Lead")?"Engineer":key)&&(!manager||d.get("Team").equals(owner)))
                    .map(d->d.getString("Name")).sorted().toList();
                default->null;
            };
            if(choices!=null){
                var options=new ArrayList<>(choices);
                if(key.equals("Lead"))options.addFirst("");
                var input=f.pick(key,options,v->v.isEmpty()?"None":v,initial);
                if(manager&&key.equals("Team")){input.setValue(owner);input.setDisable(true);}
                inputs.put(key,()->Objects.toString(input.getValue(),""));
            }else{
                var input=f.text(key,initial);
                if(Set.of("Installed","Removed","Date").contains(key))input.setPromptText("YYYY-MM-DD");
                if(key.equals("Milliseconds"))input.setPromptText("Duration in ms");
                if(key.equals("Penalty"))input.setPromptText("Seconds, optional");
                if(key.equals("Result"))input.setPromptText("Position, DNF, DNS, DSQ…");
                inputs.put(key,input::getText);
            }
        }
        var baseline=new HashMap<String,String>();
        inputs.forEach((k,v)->baseline.put(k,v.get()));
        f.save(()->{
            var changes=new LinkedHashMap<String,String>();
            inputs.forEach((key,get)->{
                if(add||!get.get().equals(baseline.get(key)))changes.put(key,get.get());
            });
            if(add&&race!=null)changes.put("race",race.get("id").toString());
            if(changes.isEmpty())throw new IllegalArgumentException("Make a change before saving.");
            return ()->app.session.formulaOne().save(book,table,index,changes);
        });
    }
    void account(UserAccount old) {
        var f=new Form(old==null?"New account":"Reset password");
        var name=f.text("Username",old==null?null:old.username());name.setDisable(old!=null);
        var role=f.pick("Role",List.of(Role.values()),Role::name,old==null?TEAM_MANAGER:old.roleCode());
        role.setDisable(old!=null);
        var team=f.pick("Team",d().history.rows("teams").stream().map(t->t.getString("Team")).toList(),
                nameValue->nameValue,old==null?null:d().history.assignment(old.accountId()));
        team.setDisable(old!=null);role.setOnAction(e->team.setDisable(role.getValue()!=TEAM_MANAGER));
        var password=f.password();
        f.save(()->{
            String username=required(name);
            Role chosen=selected(role);
            String owner=old==null&&chosen==TEAM_MANAGER?selected(team):null;
            char[] secret=password.getText().toCharArray();
            return ()->{
                if(old!=null)app.session.accounts().resetPassword(old.accountId(),secret);
                else if(owner!=null)app.session.formulaOne().createManager(d().history,username,owner,secret);
                else app.session.accounts().createAccount(new UserAccount(null,username,chosen,null,true),secret);
            };
        });
        password.clear();
    }
}
