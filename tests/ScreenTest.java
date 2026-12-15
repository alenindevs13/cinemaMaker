package ru.cinemamaker.studio;

import java.awt.*;
import java.awt.font.*;
import java.awt.geom.*;
import java.awt.image.*;
import java.io.*;
import java.util.*;
import javax.imageio.ImageIO;

// Use the actual layout and controls with a desktop Canvas adapter at different phone sizes.
public class ScreenTest implements Face.Paint {
    Graphics2D g;
    BufferedImage image;
    BufferedImage[] samples=new BufferedImage[5];
    Font font;
    ScreenTest()throws Exception{
        for(int i=0;i<5;i++)samples[i]=ImageIO.read(new File("build/filter"+i+".png"));
        font=Font.createFont(Font.TRUETYPE_FONT,new File("C:/Program Files/Android/Android Studio/plugins/design-tools/resources/layoutlib/data/fonts/RobotoStatic-Regular.ttf"));
    }
    void render(int w,int h,boolean imported)throws Exception{
        Face face=new Face();
        face.demo=!imported;face.playing=!imported;
        face.hasSound=face.sound=imported;face.position=imported?3425:733;
        face.layout(w,h,imported?9/16f:.8f);
        image=new BufferedImage(w*2,h*2,BufferedImage.TYPE_INT_RGB);
        g=image.createGraphics();g.scale(2,2);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS,RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        box(0,0,w,h,0,Face.INK);
        Face.Box b=face.video;
        Shape before=g.getClip();g.clip(new RoundRectangle2D.Float(b.x,b.y,b.w,b.h,36,36));
        BufferedImage hero=ImageIO.read(new File("build/hero.png"));
        float scale=Math.max(b.w/hero.getWidth(),b.h/hero.getHeight());
        AffineTransform tx=AffineTransform.getTranslateInstance(b.cx()-hero.getWidth()*scale/2,b.cy()-hero.getHeight()*scale/2);tx.scale(scale,scale);
        g.drawImage(hero,tx,null);g.setClip(before);
        face.draw(this);
        g.dispose();
        ImageIO.write(image,"png",new File("build/screen"+w+".png"));
    }
    public void box(float x,float y,float w,float h,float r,int c){
        g.setColor(new Color(c,true));g.fill(new RoundRectangle2D.Float(x,y,w,h,2*r,2*r));
    }
    public void line(float x,float y,float u,float v,float size,int c){
        g.setColor(new Color(c,true));g.setStroke(new BasicStroke(size,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));g.draw(new Line2D.Float(x,y,u,v));
    }
    public void poly(int c,float... xy){
        g.setColor(new Color(c,true));Path2D.Float p=new Path2D.Float();
        p.moveTo(xy[0],xy[1]);for(int i=2;i<xy.length;i+=2)p.lineTo(xy[i],xy[i+1]);
        p.closePath();g.fill(p);
    }
    public void text(String t,float x,float y,float size,int c,boolean bold,boolean center){
        Font f=font.deriveFont(bold?Font.BOLD:Font.PLAIN,size);
        g.setColor(new Color(c,true));g.setFont(f);
        Rectangle2D a=f.getStringBounds(t,g.getFontRenderContext());
        LineMetrics m=f.getLineMetrics(t,g.getFontRenderContext());
        g.drawString(t,center?x-(float)a.getWidth()/2:x,y+(m.getAscent()-m.getDescent())/2);
    }
    public void photo(int i,float x,float y,float side,float r){
        Shape old=g.getClip();g.clip(new RoundRectangle2D.Float(x,y,side,side,r*2,r*2));
        AffineTransform a=AffineTransform.getTranslateInstance(x,y-side/8);
        a.scale(side/432,side/432);g.drawImage(samples[i],a,null);g.setClip(old);
    }
    public static void main(String[] args)throws Exception{
        ScreenTest s=new ScreenTest();
        s.render(390,775,false);s.render(320,530,false);s.render(412,830,true);
        Face f=new Face();int tests=0;
        for(int w=300;w<=520;w+=10)for(int h=480;h<=1050;h+=10)for(float a:new float[]{.5625f,.8f,1,1.778f}){
            f.layout(w,h,a);
            for(int i=0;i<f.hits.length;i++){
                Face.Box b=f.hits[i];
                if(b.x<0||b.y<0||b.x+b.w>w||b.y+b.h>h)throw new AssertionError(w+"x"+h+" "+i);
                for(int j=0;j<i;j++){
                    Face.Box c=f.hits[j];
                    if(new Rectangle2D.Float(b.x,b.y,b.w,b.h).intersects(c.x,c.y,c.w,c.h))throw new AssertionError(w+"x"+h+" "+i+" overlaps "+j);
                }
            }
            tests++;
        }
        System.out.println("Checked "+tests+" sizes and aspect ratios");
    }
}