package controllers;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.image.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.*;
import java.util.function.Function;

final class Identity {
    private static final Map<String,Image> flags=new HashMap<>();
    private static final Properties tracks=new Properties();
    static {
        try(var in=Identity.class.getResourceAsStream("/images/tracks.properties")) {
            tracks.load(new InputStreamReader(in,StandardCharsets.UTF_8));
        } catch(IOException e) { throw new UncheckedIOException(e); }
    }

    static String color(String team) {
        return switch(team) {
            case "Mercedes" -> "#44988f";
            case "Ferrari" -> "#b44039";
            case "Red Bull" -> "#405580";
            case "McLaren" -> "#d07f36";
            case "Aston Martin" -> "#296b5c";
            case "Williams" -> "#3279c4";
            case "Alpine" -> "#ca76a7";
            case "Racing Bulls","RB" -> "#637de1";
            case "Audi" -> "#d34027";
            case "Cadillac" -> "#887957";
            case "Haas" -> "#868f99";
            case "Sauber","Kick Sauber" -> "#459e46";
            case "Toro Rosso" -> "#374ba6";
            case "Renault","Lotus" -> "#cba52d";
            case "Alfa Romeo" -> "#902944";
            case "AlphaTauri" -> "#324963";
            case "Force India","Racing Point Force India","Racing Point" -> "#d788ae";
            case "Caterham" -> "#217858";
            case "Marussia","Manor" -> "#df593d";
            case "HRT" -> "#9a8151";
            default -> List.of("#b36c45","#88759a","#588280","#6884a7","#baa15d","#9a5358","#536158")
                    .get(Math.floorMod(team.hashCode(),7));
        };
    }

    static boolean decorated(String key) {
        return Set.of("Country","Nationality","Driver","Team","Teams").contains(key);
    }

    static <R,T> void decorate(TableColumn<R,T> column,String key,Function<R,String> teamName) {
        boolean flag=key.equals("Country")||key.equals("Nationality");
        if(!decorated(key))return;
        column.setCellFactory(c->new TableCell<>() {
            @Override protected void updateItem(T value,boolean empty) {
                super.updateItem(value,empty);
                setGraphic(null);
                setTooltip(!empty&&value!=null&&value.toString().length()>12?new Tooltip(value.toString()):null);
                setText(empty||value==null?null:value.toString());
                if(empty||value==null)return;
                if(flag) {
                    setGraphic(flag(value.toString()));
                } else {
                    R r=getTableRow().getItem();
                    if(r==null)return;
                    String teams=teamName.apply(r);
                    if(teams==null)return;
                    setGraphic(new Rectangle(4,18,Color.web(color(teams))));
                }
                setGraphicTextGap(8);
            }
        });
    }

    static Node flag(String name) {
        var image=flags.computeIfAbsent(name,country->{
            var url=Identity.class.getResource("/images/flags/"+country+".png");
            return url==null?null:new Image(url.toExternalForm());
        });
        var icon=new ImageView(image);
        icon.setFitWidth(20);icon.setFitHeight(15);
        icon.setAccessibleText(name);
        Tooltip.install(icon,new Tooltip(name));
        return icon;
    }

    private static final Properties sources=properties("seasons/sources");
    private static final Properties faces=properties("seasons/faces");
    private static final Properties credits=properties("drivers/credits");

    private static Properties properties(String key) {
        var values=new Properties();
        try(var in=Identity.class.getResourceAsStream("/images/"+key+".properties")) {
            values.load(new InputStreamReader(in,StandardCharsets.UTF_8));
            return values;
        } catch(IOException e) { throw new UncheckedIOException(e); }
    }

    private static ImageView image(String path,String name,String credit) {
        var url=Identity.class.getResource("/images/"+path);
        var view=new ImageView(new Image(url.toExternalForm()));
        view.setAccessibleText(name);
        view.setPreserveRatio(true);
        var tip=new Tooltip(credit);
        tip.setWrapText(true);
        tip.setMaxWidth(440);
        Tooltip.install(view,tip);
        return view;
    }

    static ImageView uniform(int year,String team,String driver) {
        String key=year+"-"+team+"-"+driver;
        if(!sources.containsKey(key))return null;
        var photo=image("seasons/"+key+".png",key,"Formula 1 · "+sources.getProperty(key));
        double height=photo.getImage().getHeight();
        double size=height>=850?height*0.32:Math.min(370,height*0.53);
        photo.setViewport(new javafx.geometry.Rectangle2D(0,0,320,size));
        photo.setFitHeight(217);
        return photo;
    }

    static final int HEADSHOT_SIZE=136;

    static ImageView face(String driver) {
        if(!faces.containsKey(driver))return new ImageView();
        String path="drivers/"+driver;
        String suffix=Identity.class.getResource("/images/"+path+".png")==null?".jpg":".png";
        var view=image(path+suffix,driver,credits.getProperty(driver));
        String[] box=faces.getProperty(driver).split(" ");
        double w=view.getImage().getWidth(), h=view.getImage().getHeight();
        double size=Math.min(Math.min(w,h),Integer.parseInt(box[2])*h/80*1.22);
        double x=Math.clamp(Integer.parseInt(box[0])*w/80-size/2,0,w-size);
        double y=Math.clamp(Integer.parseInt(box[1])*h/80-size/2,0,h-size);
        view.setViewport(new javafx.geometry.Rectangle2D(x,y,size,size));
        view.setFitWidth(HEADSHOT_SIZE);
        double radius=HEADSHOT_SIZE/2.0;
        view.setClip(new Circle(radius,radius,radius));
        return view;
    }

    private static final Map<String,Image> badges=new HashMap<>();

    private static Image badge(String file) {
        var source=new Image(Identity.class.getResource("/images/seasons/"+file).toExternalForm());
        boolean tile=file.startsWith("logo-2024-")||file.equals("logo-2021-Aston Martin.png");
        boolean shield=file.equals("logo-2024-Ferrari.png");
        boolean white=file.matches("logo-20(19|2[0-3])-.*")||file.endsWith(".jpg");
        if(!tile&&!white)return source;
        int width=(int)source.getWidth(),height=(int)source.getHeight();
        var pixels=source.getPixelReader();
        var result=new WritableImage(width,height);
        var writer=result.getPixelWriter();
        int bg=pixels.getArgb(width/8,height/8);
        int channel=0;
        for(int shift:new int[]{8,16})
            if(((bg>>shift)&255)<((bg>>channel)&255))channel=shift;
        int base=(bg>>channel)&255;
        int left=width,top=height,right=0,bottom=0;
        for(int y=0;y<height;y++)for(int x=0;x<width;x++) {
            int pixel=pixels.getArgb(x,y);
            int r=pixel>>16&255,g=pixel>>8&255,b=pixel&255;
            if((pixel>>>24)==0)continue;
            if(shield) {
                if(r-g<95)writer.setArgb(x,y,pixel);
            } else if(tile) {
                int coverage=Math.clamp((((pixel>>channel)&255)-base)*255/Math.max(1,255-base),0,255);
                writer.setArgb(x,y,((pixel>>>24)*coverage/255<<24)|0x202b32);
            } else {
                int min=Math.min(r,Math.min(g,b));
                if(min>=245)continue;
                int alpha=255-min;
                int rgb=((r-min)*255/alpha<<16)|((g-min)*255/alpha<<8)|(b-min)*255/alpha;
                writer.setArgb(x,y,((pixel>>>24)*alpha/255<<24)|rgb);
            }
            if(tile&&(result.getPixelReader().getArgb(x,y)>>>24)>32) {
                left=Math.min(left,x); right=Math.max(right,x);
                top=Math.min(top,y); bottom=Math.max(bottom,y);
            }
        }
        if(right>left)return new WritableImage(result.getPixelReader(),left,top,right-left+1,bottom-top+1);
        return result;
    }

    static ImageView logo(int year,String team,int size) {
        String file=sources.getProperty("badge-"+year+"-"+team);
        if(file==null)return new ImageView();
        var logo=new ImageView(badges.computeIfAbsent(file,Identity::badge));
        logo.setPreserveRatio(true);
        logo.setAccessibleText(team+" logo");
        Tooltip.install(logo,new Tooltip(team+" · "+sources.getProperty(file)));
        logo.setFitWidth(size*1.6);
        logo.setFitHeight(size);
        return logo;
    }

    static <R,T> void teamLogos(TableColumn<R,T> column,int year) {
        column.setCellFactory(c->new TableCell<>() {
            @Override protected void updateItem(T value,boolean empty) {
                super.updateItem(value,empty);
                setGraphic(null);
                setText(null);
                if(empty||value==null)return;
                String team=value.toString();
                var mark=new StackPane(logo(year,team,30));
                mark.setMinWidth(48);
                setGraphic(Widgets.row(6,new Rectangle(4,18,Color.web(color(team))),mark));
                setText(team);
                setGraphicTextGap(7);
            }
        });
    }

    private static SVGPath outline(String circuit) {
        var track=new SVGPath();
        track.setContent(tracks.getProperty(circuit,""));
        track.setStroke(Color.web("#294b4a"));
        track.setStrokeLineJoin(StrokeLineJoin.ROUND);
        track.setStrokeWidth(3.4);
        track.setFill(null);
        return track;
    }

    static Region circuitArt(String circuit) {
        if(!tracks.containsKey(circuit))return new StackPane();
        var track=outline(circuit);
        track.setStrokeWidth(3);
        var art=new StackPane(new javafx.scene.Group(track));
        art.setMinWidth(0);
        art.setAccessibleText(circuit+" circuit map");
        var bounds=track.getLayoutBounds();
        art.widthProperty().addListener((o,old,width)->{
            double scale=Math.min(166/bounds.getHeight(),width.doubleValue()/bounds.getWidth());
            track.setScaleX(scale);
            track.setScaleY(scale);
        });
        return art;
    }
}
