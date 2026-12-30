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
        welcome();
    }
    private void welcome(){
        shell.getLeft().setVisible(false);
        shell.getLeft().setManaged(false);
        ((BorderPane)shell.getCenter()).getTop().setVisible(false);
        ((BorderPane)shell.getCenter()).getTop().setManaged(false);
        var signIn=button("Sign in","primary",edit::login);
        signIn.setDefaultButton(true);
        var intro=new VBox(12,label("FORMULA 1    /    TEAM OPERATIONS","kicker"),label("Pitwall","raceTitle"),
            label("Sign in to manage the championship.","raceInfo"),signIn);
        intro.setPadding(new Insets(36));intro.setAlignment(Pos.CENTER_LEFT);
        var hero=new StackPane(new RaceArtwork(),intro);
        hero.setMaxSize(1050,245);
        hero.setMinHeight(235);
        content(hero);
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
    void reload() {load(data.season.seasonId());}
    private void load(Long id) {
        run(()->SeasonData.signed(session,id),this::render);
    }
    private void render(SeasonData result) {
        shell.getLeft().setVisible(true);
        shell.getLeft().setManaged(true);
        ((BorderPane)shell.getCenter()).getTop().setManaged(true);
        ((BorderPane)shell.getCenter()).getTop().setVisible(true);
        data=result;
        years.getItems().setAll(data.seasons);
        years.setValue(data.season);
        identity.setText(session.currentUser().username());
        scope.setText(is(TEAM_MANAGER)?Objects.toString(data.history.assignment(session.currentUser().accountId()),"No team assigned"):
            session.currentUser().roleCode().name().replace('_',' '));
        login.setText("Sign out");
        nav.getChildren().clear();links.clear();
        group("CHAMPIONSHIP");
        link("Overview","M1 1H8V8H1Z M12 1H19V8H12Z M1 12H8V19H1Z M12 12H19V19H12Z");
        link("Calendar","M2 4H18V19H2Z M6 1V6 M14 1V6 M2 9H18 M6 13H7 M11 13H12");
        link("Standings","M2 18V10H7V18 M7 18V3H13V18 M13 18V7H18V18 M1 18H19");
        link("Pit analysis","M10 4A7.5 7.5 0 1 0 10.01 4 M8 1H12 M10 1V4 M15 6L18 3 M10 11L13 8");
        group("OPERATIONS");
        link("Teams","M10 1L18 4V10Q18 16 10 20Q2 16 2 10V4Z M6 10L9 13L14 7");
        link("Drivers","M8 2A4 4 0 1 0 8.01 2 M1 18Q1 12 8 12Q15 12 15 18 M15 3Q21 6 15 9 M16 12Q20 13 20 18");
        link("Personnel","M2 6H18V18H2Z M7 6V2H13V6 M2 11H18 M9 11V13H11V11");
        link("Garage","M2 19V7L10 2L18 7V19Z M6 19V10H14V19 M6 13H14 M6 16H14");
        link("Circuits","M4 1V20 M4 3C10 -1 13 7 19 3V12C13 16 10 8 4 12");
        if (is(ADMIN)) link("Accounts","M4 9H17V19H4Z M6 9V5A4.5 4.5 0 0 1 15 5V9 M10 13V15");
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
                    if(!signed.formulaOne().ready())
                        throw new ServiceException(ErrorCode.DATABASE,"Run 11_f1.sql and sign in as administrator to import seasons.");
                    return Map.entry(signed,SeasonData.signed(signed,null));
                }
                catch (Exception e) {signed.close();throw e;}
            } finally {Arrays.fill(password,'\0');}
        }, result -> {session=result.getKey();section="Overview";render(result.getValue());});
    }
    private void signOut() {
        session.close();session=null;section="Overview";
        page.getChildren().clear(); nav.getChildren().clear();identity.setText("");scope.setText("");
        data=null;links.clear();years.getItems().clear();welcome();
    }
    void content(Node n) {page.getChildren().setAll(n);}
    void go(String name) {
        section=name; heading.setText(name);
        links.forEach((k,b)->b.getStyleClass().remove("selected"));
        links.get(name).getStyleClass().add("selected");
        if(name.equals("Accounts")&&is(ADMIN))accounts();
        else new F1Views(this,data.history).open(name);
    }
    VBox metric(String name,String value) {
        var box=new VBox(3,label(name,"muted"),label(value,"stat"));
        box.getStyleClass().add("metric");box.setPrefWidth(1);HBox.setHgrow(box,Priority.ALWAYS);return box;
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
    @FunctionalInterface interface Write {void save() throws Exception;}
    void commit(Write change) {run(()->{change.save();return true;},ok->reload());}
    void detail(String title,Runnable back,Region child) {
        VBox box=new VBox(14,row(14,button("←   Back","secondary",back),label(title,"panelTitle")),child);
        VBox.setVgrow(child,Priority.ALWAYS);content(box);
    }
    private void accounts() {
        run(()->session.accounts().listAccounts(),users->{
            var accounts=new Grid<>(users,"accounts").col("Username",195,UserAccount::username).col("Role",160,UserAccount::roleCode)
                    .col("Team",180,u->Objects.toString(data.history.assignment(u.accountId()),"—")).col("Status",120,u->u.enabled()?"Enabled":"Disabled");
            accounts.action("Password",edit::account).action("Enable / disable",u->{
                if(confirm((u.enabled()?"Disable ":"Enable ")+u.username()+"?"))
                    commit(()->session.accounts().setEnabled(u.accountId(),!u.enabled()));
            });
            accounts.action("Assign team",u->{
                if(u.roleCode()!=TEAM_MANAGER){message("Select a team manager.");return;}
                var names=new ArrayList<String>();
                names.add("Unassigned");
                for(var team:data.history.rows("teams"))names.add(team.getString("Team"));
                var choice=new ChoiceDialog<>(Objects.toString(data.history.assignment(u.accountId()),"Unassigned"),names);
                style(choice,window());choice.setTitle("Team access");choice.setHeaderText(u.username()+"  ·  "+data.history.year);
                choice.showAndWait().ifPresent(team->commit(()->session.formulaOne().assign(data.history,u,team)));
            });
            accounts.add("+ Account",()->edit.account(null));content(accounts);
        });
    }
}
