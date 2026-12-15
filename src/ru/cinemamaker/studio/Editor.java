package ru.cinemamaker.studio;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.widget.*;


final class Editor extends ViewGroup implements Face.Paint {
    interface Actions {
        void press(int id);
        void adjust(int value);
        void scrub(int value,boolean dragging);
    }
    final Face face=new Face();
    final TextureView video;
    private final FrameLayout frame;
    private final View[] taps=new View[face.hits.length];
    private final Actions actions;
    private final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Path path=new Path();
    private final RectF rect=new RectF();
    private final Typeface type=Typeface.create("sans-serif",Typeface.NORMAL);
    private final Typeface medium=Typeface.create("sans-serif-medium",Typeface.NORMAL);
    private final Paint.FontMetrics metrics=new Paint.FontMetrics();
    private float scale,off,aspect=.8f;
    private Bitmap[] photos;
    private boolean scrubbing;
    private final String[] lastText=new String[taps.length];
    private final class Track extends SeekBar {
        final boolean primary;
        boolean drag;
        Track(Context c,boolean power){
            super(c);primary=power;
            setBackground(null);
            setSplitTrack(false);
            setThumb(null);
            setProgressDrawable(null);
            setMin(0);setMax(primary?100:7000);
            setContentDescription(primary?"Сила эффекта":"Позиция видео");
            setOnSeekBarChangeListener(new OnSeekBarChangeListener(){
                public void onStartTrackingTouch(SeekBar s){drag=true;if(!primary)scrubbing=true;}
                public void onStopTrackingTouch(SeekBar s){
                    drag=false;
                    if(!primary){scrubbing=false;actions.scrub(s.getProgress(),false);}
                }
                public void onProgressChanged(SeekBar s,int v,boolean user){
                    if(!user)return;
                    if(primary)actions.adjust(v);
                    else actions.scrub(v,drag);
                }
            });
        }
        @Override protected void onDraw(Canvas c){}
        @Override public boolean onTouchEvent(MotionEvent e){
            if(e.getActionMasked()==MotionEvent.ACTION_DOWN)getParent().requestDisallowInterceptTouchEvent(true);
            return super.onTouchEvent(e);
        }
    }
    Editor(Context ctx,Actions a){
        super(ctx);actions=a;
        setBackgroundColor(Face.INK);
        frame=new FrameLayout(ctx);
        video=new TextureView(ctx);
        frame.addView(video,new FrameLayout.LayoutParams(-1,-1));
        frame.setClipToOutline(true);
        frame.setOutlineProvider(new ViewOutlineProvider(){
            public void getOutline(View view,Outline out){
                out.setRoundRect(0,0,view.getWidth(),view.getHeight(),18*scale);
            }
        });
        frame.setOnClickListener(v->actions.press(Face.PLAY));
        frame.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        addView(frame);
        for(int i=0;i<taps.length;i++){
            int id=i;
            View v;
            if(id==Face.TIME||id==Face.POWER)v=new Track(ctx,id==Face.POWER);
            else{
                v=new View(ctx){
                    @Override public CharSequence getAccessibilityClassName(){return "android.widget.Button";}
                    @Override public void setPressed(boolean value){super.setPressed(value);Editor.this.invalidate();}
                };
                v.setOnClickListener(k->{k.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);actions.press(id);});
            }
            v.setFocusable(true);
            taps[id]=v;addView(v);
        }
        update();
    }
    void clip(Clip c){
        aspect=c.aspect();face.demo=c.demo();face.hasSound=c.audio>=0;
        photos=null;requestLayout();update();
    }
    void samples(Bitmap[] b){photos=b;invalidate();}
    void position(int ms){
        if(!scrubbing){
            face.position=Math.max(0,Math.min(face.duration,ms));
            ((Track)taps[Face.TIME]).setProgress(face.position);
            invalidate();
        }
    }
    private void label(int index,String title){
        if(!title.equals(lastText[index])){
            lastText[index]=title;taps[index].setContentDescription(title);
        }
    }
    void update(){
        Track timeline=(Track)taps[Face.TIME];
        timeline.setMax(Math.max(1,face.duration));
        if(!scrubbing)timeline.setProgress(face.position);
        ((Track)taps[Face.POWER]).setProgress(face.bypass?0:face.power);
        label(Face.EXPORT,"Экспорт в MP4");label(Face.PICK,face.demo?"Выбрать видео":"Заменить видео");
        label(Face.COMPARE,face.bypass?"Вернуться к эффекту":"Посмотреть оригинал");
        label(Face.SOUND,!face.hasSound?"Без звуковой дорожки":face.sound?"Выключить звук":"Включить звук");
        label(Face.PLAY,face.playing?"Пауза":"Воспроизвести");
        for(int i=0;i<5;i++){
            label(Face.FIRST+i,Face.NAMES[i]);
            taps[Face.FIRST+i].setSelected(i==face.mode&&!face.bypass);
        }
        invalidate();
    }
    private int px(float x){return Math.round(scale*x);}
    private void size(View v,Face.Box b){
        v.measure(MeasureSpec.makeMeasureSpec(px(b.w),MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(px(b.h),MeasureSpec.EXACTLY));
    }
    @Override protected void onMeasure(int ws,int hs){
        int w=MeasureSpec.getSize(ws),h=MeasureSpec.getSize(hs);
        if(w<=0||h<=0){setMeasuredDimension(w,h);return;}
        scale=Math.min(getResources().getDisplayMetrics().density,Math.min(w/306f,h/480f));
        float width=Math.min(w/scale,510);
        off=(w-width*scale)/2;
        face.layout(width,h/scale,aspect);
        size(frame,face.video);
        for(int i=0;i<taps.length;i++){
            size(taps[i],face.hits[i]);
            if(taps[i] instanceof Track){
                int padding=px(i==Face.POWER?7:4);
                taps[i].setPadding(padding,0,padding,0);
            }
        }
        setMeasuredDimension(w,h);
    }
    private void place(View v,Face.Box b){
        int x=Math.round(off+b.x*scale),y=px(b.y);
        v.layout(x,y,x+v.getMeasuredWidth(),y+v.getMeasuredHeight());
    }
    @Override protected void onLayout(boolean changed,int left,int top,int right,int bottom){
        if(face.video==null)return;
        place(frame,face.video);frame.invalidateOutline();
        for(int i=0;i<taps.length;i++)place(taps[i],face.hits[i]);
    }
    private Canvas canvas;
    @Override protected void dispatchDraw(Canvas c){
        super.dispatchDraw(c);
        if(face.video==null)return;
        c.save();c.translate(off,0);c.scale(scale,scale);
        canvas=c;
        face.draw(this);
        for(int i=0;i<taps.length;i++)if(taps[i].isPressed()||taps[i].isFocused()&&!isInTouchMode()){
            Face.Box b=face.hits[i];box(b.x,b.y,b.w,b.h,16,0x24ffffff);
        }
        canvas=null;c.restore();
    }
    @Override public void box(float x,float y,float w,float h,float r,int color){
        brush.setColor(color);canvas.drawRoundRect(x,y,x+w,y+h,r,r,brush);
    }
    @Override public void line(float x,float y,float u,float v,float s,int c){
        brush.setColor(c);brush.setStrokeCap(Paint.Cap.ROUND);brush.setStrokeWidth(s);canvas.drawLine(x,y,u,v,brush);
    }
    @Override public void poly(int color,float... xy){
        brush.setColor(color);path.rewind();path.moveTo(xy[0],xy[1]);
        for(int i=2;i<xy.length;i+=2)path.lineTo(xy[i],xy[i+1]);
        path.close();canvas.drawPath(path,brush);
    }
    @Override public void text(String t,float x,float y,float s,int color,boolean bold,boolean center){
        brush.setColor(color);brush.setTypeface(bold?medium:type);brush.setTextSize(s);
        brush.setTextAlign(center?Paint.Align.CENTER:Paint.Align.LEFT);
        brush.getFontMetrics(metrics);
        canvas.drawText(t,x,y-(metrics.ascent+metrics.descent)/2,brush);
    }
    @Override public void photo(int i,float x,float y,float side,float r){
        if(photos==null){box(x,y,side,side,r,0xff25262a);return;}
        canvas.save();rect.set(x,y,x+side,y+side);
        path.rewind();path.addRoundRect(rect,r,r,Path.Direction.CW);
        canvas.clipPath(path);brush.setColor(Face.WHITE);
        canvas.drawBitmap(photos[i],null,rect,brush);canvas.restore();
    }
}