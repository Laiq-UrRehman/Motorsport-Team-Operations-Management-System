package controllers;

import java.util.*;
import java.util.function.*;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.*;
import javafx.collections.transformation.*;
import javafx.geometry.*;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.shape.*;
import javafx.util.StringConverter;
import javafx.stage.Window;

final class Widgets {
    static Label label(String s, String style) {
        Label l = new Label(s);
        l.getStyleClass().add(style);
        return l;
    }
    static HBox row(double space, Node... children) {
        HBox h = new HBox(space, children);
        h.setAlignment(Pos.CENTER_LEFT);
        return h;
    }
    static Region gap() { Region r = new Region(); HBox.setHgrow(r,Priority.ALWAYS); return r; }
    static Button button(String text, String style, Runnable action) {
        Button b = new Button(text);
        b.getStyleClass().add(style);
        b.setOnAction(e -> action.run());
        return b;
    }
    static SVGPath icon(String shape) {
        SVGPath graphic = new SVGPath();
        graphic.setContent(shape);
        graphic.getStyleClass().add("glyph");
        graphic.setStrokeLineJoin(StrokeLineJoin.ROUND);
        graphic.setStrokeLineCap(StrokeLineCap.ROUND);
        return graphic;
    }
    static void style(Dialog<?> dialog, Window owner) {
        dialog.initOwner(owner);
        dialog.getDialogPane().getStylesheets().add(Widgets.class.getResource("/styles.css").toExternalForm());
        dialog.setHeaderText(null);
    }
    static <T> StringConverter<T> display(Function<T,String> value) {
        return new StringConverter<>() {
            @Override public String toString(T item) { return item==null ? "" : value.apply(item); }
            @Override public T fromString(String s) { return null; }
        };
    }
    static class Grid<T> extends VBox {
        final TableView<T> table = new TableView<>();
        final HBox tools = row(10);
        private final List<Function<T,?>> values = new ArrayList<>();
        private final List<Button> actions = new ArrayList<>();
        Grid(List<T> items,String noun) {
            setSpacing(14);
            var source = new FilteredList<>(FXCollections.observableArrayList(items));
            var order = new SortedList<>(source);
            order.comparatorProperty().bind(table.comparatorProperty());
            table.setItems(order);
            table.setPlaceholder(label("No matching "+noun,"muted"));
            table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
            TextField filter = new TextField();
            filter.setPromptText("Search "+noun);
            filter.setPrefWidth(230);
            Label count = label(items.size()+" records","muted");
            filter.textProperty().addListener((o,a,q) -> {
                String key=q.strip().toLowerCase(Locale.ROOT);
                source.setPredicate(item -> values.stream().anyMatch(fn ->
                        Objects.toString(fn.apply(item),"").toLowerCase(Locale.ROOT).contains(key)));
                count.setText(source.size()+" records");
            });
            table.setRowFactory(t -> {
                TableRow<T> r = new TableRow<>();
                r.setOnMouseClicked(e -> {
                    if (!r.isEmpty() && e.getClickCount()==2)
                        actions.stream().filter(b->b.getText().matches("Open|View race|Details|History|Driver stops|Incidents"))
                                .findFirst().ifPresent(Button::fire);
                });
                return r;
            });
            tools.getChildren().addAll(filter,count,gap());
            getChildren().addAll(tools,table);
            setVgrow(table, Priority.ALWAYS);
        }
        private Function<T,String> teamName=r->null;
        void teamColor(Function<T,String> team) { teamName=team; }
        <V> Grid<T> col(String name,double width,Function<T,V> value) {
            values.add(value);
            TableColumn<T,V> c = new TableColumn<>(name);
            c.setPrefWidth(width);
            c.setCellValueFactory(f -> new ReadOnlyObjectWrapper<>(value.apply(f.getValue())));
            if(name.equals("Team")||name.equals("Teams"))
                teamName=r->Objects.toString(value.apply(r),null);
            Identity.decorate(c,name,r->teamName.apply(r));
            table.getColumns().add(c);
            return this;
        }
        Grid<T> action(String text,Consumer<T> fn) {
            return action(text,item->true,fn);
        }
        Grid<T> action(String text,Predicate<T> permitted,Consumer<T> fn) {
            var b=button(text,text.equals("Delete")?"danger":"secondary",() -> fn.accept(table.getSelectionModel().getSelectedItem()));
            var selected=table.getSelectionModel().selectedItemProperty();
            b.disableProperty().bind(javafx.beans.binding.Bindings.createBooleanBinding(
                    ()->selected.get()==null||!permitted.test(selected.get()),selected));
            actions.add(b);
            tools.getChildren().add(b);
            return this;
        }
        void add(String text, Runnable fn) { tools.getChildren().add(button(text,"primary",fn)); }
    }
}
