package ru.cinemamaker.studio;

import java.util.Locale;

/** A density independent layout shared by the Android canvas and the desktop layout tests. */
final class Face {
    static final int EXPORT=0, PICK=1, COMPARE=2, PLAY=3, TIME=4, SOUND=5, POWER=6, FIRST=7;
    static final String[] NAMES={"Шлейф","Глитч","Красный","Нуар","Плёнка"};
    static final int INK=0xff0e0f11, WHITE=0xfff6f7fa, MUTED=0xffadaeb5, TRACK=0xff393a40,
        LIME=0xffd2ff66, GLASS=0xb5121215;
    static final class Box {
        final float x,y,w,h;
        Box(float xx,float yy,float ww,float hh){x=xx;y=yy;w=ww;h=hh;}
        float cx(){return x+w/2;}float cy(){return y+h/2;}
    }
    interface Paint {
        void box(float x,float y,float w,float h,float radius,int color);
        void line(float x,float y,float u,float v,float size,int color);
        void poly(int color,float... points);
        void text(String title,float x,float y,float size,int color,boolean bold,boolean centered);
        void photo(int id,float x,float y,float side,float radius);
    }
    final Box[] hits=new Box[FIRST+NAMES.length];
    Box video;
    boolean demo=true,bypass,playing=true,sound,hasSound;
    int mode=0, power=100,position,duration=7000;
    float width, height, margin, step, card, pad, playY, adjustY, tilesY, middle;
    void layout(float w,float h,float aspect){
        width=w;height=h;
        boolean small=h<645;
        margin=w<360?13:18;
        float content=w-margin*2;
        float header=small?58:70;
        step=(content+10)/5;
        card=Math.min(small?53:68,step-12);
        float tileHeight=card+31;
        adjustY=h-(small?29:40);
        tilesY=adjustY-(small?32:42)-tileHeight;
        playY=tilesY-(small?31:43);
        float available=playY-(small?26:33)-header;
        float vw=Math.min(content,available*aspect),vh=vw/aspect;
        middle=header+available/2;
        video=new Box((w-vw)/2,middle-vh/2,vw,vh);
        pad=Math.min(18,Math.max(10,w*.04f));
        hits[EXPORT]=new Box(w-margin-111,(header-50)/2,111,50);
        float top=demo?video.y+5:header+5;
        float edge=video.w>=218 ? video.x : margin;
        hits[PICK]=demo?new Box(w/2-91,video.y+video.h-63,182,52):new Box(edge+3,top,111,46);
        hits[COMPARE]=new Box(w-edge-51,top,46,46);
        hits[PLAY]=new Box(margin-9,playY-24,46,48);
        hits[SOUND]=new Box(w-margin-33,playY-24,43,48);
        hits[TIME]=new Box(margin+84,playY-24,content-164,48);
        hits[POWER]=new Box(margin+56,adjustY-24,content-108,48);
        for(int i=0;i<5;i++){
            float center=margin+step*(i+.5f)-5;
            hits[FIRST+i]=new Box(center-step/2+1,tilesY-3,step-2,tileHeight+4);
        }
    }
    static String clock(int ms){
        int n=Math.max(0,ms/1000);
        return String.format(Locale.ROOT,"%02d:%02d",n/60,n%60);
    }
    static void capsule(Paint p,Box b,float w,float h,int color){
        p.box(b.cx()-w/2,b.cy()-h/2,w,h,h/2,color);
    }
    static void mark(Paint p,float x,float y,float s,int c){
        for(int i=0;i<3;i++){
            float a=x+i*8*s;
            p.poly(c,a,y+9*s,a+7*s,y-9*s,a+12.6f*s,y-9*s,a+5.6f*s,y+9*s);
        }
    }
    static void slider(Paint p,Box b,float value,boolean primary){
        float r=primary?7:4, x=b.x+r, l=b.w-2*r, y=b.cy();
        int fill=primary?LIME:WHITE;
        float f=Math.max(0,Math.min(1,value))*l;
        p.box(x,y-1.6f,l,3.2f,1.6f,TRACK);
        if(f>0)p.box(x,y-1.6f,f,3.2f,1.6f,fill);
        p.box(x+f-r,y-r,2*r,2*r,r,fill);
    }
    void draw(Paint p){
        Box b=hits[EXPORT];float x=b.cx(),y=b.cy();
        mark(p,margin,y,.95f,LIME);
        p.text("Cinema Maker",margin+35,y,width<350?15:18,WHITE,true,false);
        capsule(p,b,111,38,LIME);
        p.text("Экспорт",x-10,y,14,INK,true,true);
        p.line(x+30,y+4,x+38,y-4,1.9f,INK);
        p.line(x+31,y-4,x+38,y-4,1.9f,INK);
        p.line(x+38,y-4,x+38,y+3,1.9f,INK);

        b=hits[PICK];x=b.cx();y=b.cy();
        if(demo){
            float top=hits[COMPARE].cy(), edge=width-hits[COMPARE].x-51;
            p.box(edge+12,top-12,65,24,12,GLASS);
            p.box(edge+22,top-2.5f,5,5,2.5f,LIME);
            p.text("ДЕМО",edge+48,top,10.5f,WHITE,true,true);
            capsule(p,b,177,44,0xf4f7f7f7);
            p.line(x-65,y,x-53,y,1.8f,INK);p.line(x-59,y-6,x-59,y+6,1.8f,INK);
            p.text("Выбрать видео",x+12,y,14,INK,true,true);
        }else{
            capsule(p,b,102,34,GLASS);
            p.line(x-38,y,x-28,y,1.7f,WHITE);p.line(x-33,y-5,x-33,y+5,1.7f,WHITE);
            p.text("Заменить",x+10,y,13,WHITE,true,true);
        }
        b=hits[COMPARE];x=b.cx();y=b.cy();
        capsule(p,b,36,36,bypass?LIME:GLASS);
        int color=bypass?INK:WHITE;
        p.box(x-8,y-6,6,12,1.5f,color);
        p.line(x+.5f,y-9,x+.5f,y+9,1.45f,color);
        p.line(x+4,y-5.3f,x+8,y-5.3f,1.45f,color);
        p.line(x+8,y-5.3f,x+8,y+5.3f,1.45f,color);
        p.line(x+4,y+5.3f,x+8,y+5.3f,1.45f,color);
        if(bypass){
            y=hits[PICK].cy()+46;
            if(demo)y=hits[COMPARE].cy()+42;
            p.box(width/2-43,y-14,86,28,14,GLASS);
            p.text("Оригинал",width/2,y,12,WHITE,true,true);
        }

        x=hits[PLAY].cx();y=playY;
        if(!playing)p.poly(WHITE,x-6,y-9,x+9,y,x-6,y+9);
        else{p.box(x-6.5f,y-8,4.6f,16,1.25f,WHITE);p.box(x+2,y-8,4.6f,16,1.25f,WHITE);}
        p.text(clock(position),margin+57,y,12.2f,WHITE,true,true);
        slider(p,hits[TIME],duration>0?(float)position/duration:0,false);
        p.text(clock(duration),width-margin-54,y,12.2f,MUTED,false,true);
        x=hits[SOUND].cx();int c=hasSound?WHITE:0xff797a81;
        p.poly(c,x-10,y-3.5f,x-6,y-3.5f,x,y-8,x,y+8,x-6,y+3.5f,x-10,y+3.5f);
        if(sound&&hasSound){
            for(int i=0;i<2;i++){
                float a=x+3+4*i,h=3+3*i;
                p.line(a,y-h,a+1.6f,y,1.6f,c);p.line(a+1.6f,y,a,y+h,1.6f,c);
            }
        }else{
            p.line(x+4,y-3,x+10,y+3,1.6f,c);p.line(x+10,y-3,x+4,y+3,1.6f,c);
        }
        for(int i=0;i<5;i++){
            x=hits[FIRST+i].cx();y=tilesY+3;
            boolean selected=mode==i&&!bypass;
            float radius=Math.min(14,card*.22f);
            if(selected){
                p.box(x-card/2-3,y-3,card+6,card+6,radius+3,LIME);
                p.box(x-card/2-1.3f,y-1.3f,card+2.6f,card+2.6f,radius+1.3f,INK);
            }
            p.photo(i,x-card/2+1,y+1,card-2,radius-1);
            p.text(NAMES[i],x,y+card+15,Math.min(12.5f,step*.188f),selected?LIME:WHITE,selected,true);
        }
        p.text("Сила",margin,adjustY,14,WHITE,true,false);
        slider(p,hits[POWER],bypass?0:power*.01f,true);
        p.text((bypass?0:power)+"%",width-margin-20,adjustY,14,bypass?MUTED:LIME,true,true);
    }
}