package controllers;

import javafx.scene.canvas.Canvas;
import javafx.scene.control.*;
import javafx.scene.paint.Color;
import javafx.scene.text.*;
import org.bson.Document;

final class Tyre {
    private static Canvas icon(String name) {
        String color=switch(name) {
            case "Soft" -> "#ff4848";
            case "Medium" -> "#ffda36";
            case "Intermediate" -> "#49cd73";
            case "Wet" -> "#449aff";
            case "Supersoft" -> "#fa6464";
            case "Ultrasoft" -> "#bd83ff";
            case "Hypersoft" -> "#ffa1ca";
            default -> "#f2f3ef";
        };
        var canvas=new Canvas(30,30);
        var g=canvas.getGraphicsContext2D();
        g.setFill(Color.web("#24272a"));g.fillOval(0,0,30,30);
        g.setStroke(Color.web(color));g.setLineWidth(2.4);g.strokeOval(3,3,24,24);
        g.setFill(Color.web(color));g.setFont(Font.font("System",FontWeight.BOLD,12));
        g.setTextAlign(TextAlignment.CENTER);
        g.fillText(name.substring(0,1),15,19);
        canvas.setAccessibleText(name);
        return canvas;
    }

    static <T> void cells(TableColumn<Document,T> column) {
        column.setCellFactory(c->new TableCell<>() {
            @Override protected void updateItem(T value,boolean empty) {
                super.updateItem(value,empty);
                String name=empty||value==null?null:value.toString();
                setText(name);
                setGraphic(name==null?null:icon(name));
                setGraphicTextGap(8);
                var stop=getTableRow().getItem();
                setTooltip(name==null||stop==null?null:new Tooltip(name+
                        (stop.getBoolean("Simulated",false)?" · Simulated change":" · Recorded stint")));
            }
        });
    }
}
