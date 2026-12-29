package controllers;

import javafx.scene.canvas.*;
import javafx.scene.layout.Region;
import javafx.scene.paint.*;
import javafx.scene.text.*;
import java.util.Random;

final class RaceArtwork extends Region {
    private final Canvas canvas = new Canvas();
    private GraphicsContext g;
    RaceArtwork() {
        setMouseTransparent(true);
        getChildren().add(canvas);
    }
    private void paint(String color) { g.setFill(Color.web(color)); }
    private void path(String color, String shape) {
        paint(color);
        g.beginPath();
        g.appendSVGPath(shape);
        g.fill();
    }
    private void line(String color, double width, double x1, double y1, double x2, double y2) {
        g.setStroke(Color.web(color)); g.setLineWidth(width); g.strokeLine(x1,y1,x2,y2);
    }
    private void disc(String color,double x,double y,double radius) {
        paint(color); g.fillOval(x-radius,y-radius,radius*2,radius*2);
    }
    @Override protected void layoutChildren() {
        double width=getWidth(), height=getHeight();
        canvas.setWidth(width); canvas.setHeight(height);
        g=canvas.getGraphicsContext2D();
        g.save();
        g.beginPath(); g.moveTo(10,0); g.lineTo(width-10,0); g.quadraticCurveTo(width,0,width,10);
        g.lineTo(width,height-10); g.quadraticCurveTo(width,height,width-10,height);
        g.lineTo(10,height); g.quadraticCurveTo(0,height,0,height-10);
        g.lineTo(0,10); g.quadraticCurveTo(0,0,10,0); g.clip();
        double scale=Math.min(height/245,width/930);
        g.translate(width-590*scale, height-245*scale);
        g.scale(scale,scale);
        g.setFill(new LinearGradient(0,0,0,1,true,CycleMethod.NO_CYCLE,
            new Stop(0,Color.web("#aabec2")),new Stop(1,Color.web("#efdfbf"))));
        g.fillRect(-120,-200,710,450);
        disc("#f9e7bb",384,77,49);
        for (int i=0;i<6;i++) line("#f7eada88",1,i*56,23+i*13,145+i*62,23+i*13);
        Random rand=new Random(5);
        for (int layer=0; layer<2; layer++) {
            String tone=layer==0?"#99aaaa":"#758987";
            for (double x=0;x<600;) {
                int w=8+rand.nextInt(24), h=rand.nextInt(72-layer*23)+10;
                if (x>330 && x<445) h/=2;
                paint(tone); g.fillRect(x,143-h,w,h);
                if (h>46) g.fillRect(x+4,135-h,w-8,10);
                for(int y=148-h;y<138;y+=5) line("#d9ddd338",1,x+2,y,x+w-2,y);
                x+=w+rand.nextInt(4);
            }
        }
        path("#667d7f","M203 134V55H220V134 M226 134V36H247V134 M253 134V63H269V134 M230 36V29H243V36");
        for(int i=0;i<13;i++) line("#8da0a0",1,228,40+5*i,245,40+5*i);
        line("#617478",1,237,30,237,10);
        for(int i=0;i<3;i++) {
            int x=440+42*i;
            path("#63787b","M"+x+" 140 l12 -92 h17 l-4 92 Z");
            for(int j=0;j<5;j++) line("#a2b2ae",1,x+4+j*4,137,x+14+j*3,48);
        }
        path("#596f72","M433 45 Q482 35 573 40 L560 49 L449 52 Q437 51 433 45");
        for (int i=0;i<12;i++) {
            double a=i*Math.PI/6;
            line("#71868897",.8,146,90,146+40*Math.cos(a),90+40*Math.sin(a));
            disc("#7d9191",146+40*Math.cos(a),90+40*Math.sin(a),2.6);
        }
        g.setStroke(Color.web("#829795"));g.setLineWidth(2);g.strokeOval(106,50,80,80);
        line("#768889",3,131,136,146,90);line("#768889",3,161,136,146,90);
        paint("#afbfba"); g.fillRect(-20,140,620,48);
        for (int i=0;i<85;i++) {
            int x=rand.nextInt(590),y=142+rand.nextInt(34);
            line("#e4deca77",1,x,y,x+rand.nextInt(45),y);
        }
        paint("#596e6d");g.fillRect(0,135,600,5);
        paint("#536360");g.fillRect(0,172,600,75);
        for (int i=0;i<12;i++) {
            int x=rand.nextInt(590),y=180+rand.nextInt(65);
            line("#aec2ba3d",1,x,y,x+rand.nextInt(110),y);
        }
        line("#bcb9a7",2,0,229,600,229);
        for(int i=0;i<10;i++) line(i%2==0?"#bc7452":"#e2d6bd",6,62*i,236,62*(i+1),236);
        g.setFill(new LinearGradient(0,0,158,0,false,CycleMethod.NO_CYCLE,
            new Stop(0,Color.web("#e7e7df")),new Stop(1,Color.TRANSPARENT)));
        g.fillRect(-2,-200,165,460);
        paint("#e7e7df");g.fillRect(-2000,-200,2000,460);
        car();
        g.restore();
    }
    private void car() {
        paint("#1c2325a0");g.fillOval(82,208,460,14);
        path("#182127","M83 204L106 196L130 196L159 186L399 172L465 168L512 187L506 206L209 208L151 202L115 208H83Z");
        path("#1f292f","M459 181L477 135H514L513 175L497 183Z M471 141L466 126L527 128L523 142Z");
        path("#bd8952","M472 131H524L523 135H474Z");
        path("#eeeade","M95 197L134 190L242 162L285 161L321 155L336 130H353L384 146L465 170L441 184L319 186L260 176L164 193L112 201Z");
        path("#223039","M95 202L230 173L273 166L308 170L339 150L405 162L455 178L418 202L259 205L220 190L170 198Z");
        path("#bd7044","M108 198L235 167L285 164L306 168L341 144L427 164L371 157L334 153L312 173L240 173L138 198Z");
        path("#f7f3e7","M277 178L346 164L437 172L376 177L348 195L266 199Z");
        path("#35494e","M269 174L310 171L288 188H267L256 180Z");
        path("#121c22","M278 177L303 173L292 184H273Z M339 134L344 132L353 135L352 142H339Z");
        path("#161f24","M241 162L269 148L310 145L332 153L327 156L307 149L278 151L250 164Z");
        disc("#b57045",296,155,9);
        path("#20252b","M285 152L299 151L300 155L285 157Z M261 204L404 201L442 187L435 206L255 209Z");
        line("#202329",3,287,163,276,150);
        path("#e7e1d3","M82 199L124 196L122 208L79 210Z M128 202L142 196L141 206H126Z");
        line("#ba6941",3,81,206,121,203);
        paint("#283538");g.setFont(Font.font("SansSerif",FontWeight.BOLD,FontPosture.ITALIC,17));g.fillText("27",316,188);
        line("#e3e2d8",1,350,129,350,121);
        wheel(186,181,34); wheel(449,180,36);
    }
    private void wheel(int x,int y,int r) {
        disc("#151b1d",x,y,r);disc("#272c2d",x,y,r-3);
        disc("#b8a47d",x,y,r-6);disc("#181e21",x,y,r-7);
        disc("#657072",x,y,21);disc("#20282a",x,y,19);
        for (int i=0;i<14;i++) {
            double a=i*Math.PI/7;
            line("#515c5e",2,x,y,x+18*Math.cos(a),y+18*Math.sin(a));
        }
        disc("#10191e",x,y,9);disc("#a6abaa",x,y,5);disc("#373b39",x,y,3);
    }
}
