package ru.cinemamaker.studio;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.concurrent.*;


public final class MainActivity extends Activity implements Editor.Actions,Preview.Listener,TextureView.SurfaceTextureListener {
    private static final int PICK_VIDEO=73;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final int[] levels={100,68,100,100,72};
    private Editor editor;
    private Face face;
    private Clip clip;
    private Preview preview;
    private boolean ready,foreground,loading,destroyed;
    private Export job;
    private int loadId;
    private Dialog sheet;
    private TextView message;
    private ProgressBar progress;
    private Toast toast;
    private final Runnable tick=new Runnable(){
        public void run(){
            if(!foreground)return;
            if(ready&&preview!=null&&face.playing)editor.position(preview.position);
            ui.postDelayed(this,100);
        }
    };
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        Window window=getWindow();
        if(Build.VERSION.SDK_INT>=30)window.setDecorFitsSystemWindows(false);
        else window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        window.setStatusBarColor(Color.TRANSPARENT);window.setNavigationBarColor(Color.TRANSPARENT);
        FrameLayout root=new FrameLayout(this);
        root.setBackgroundColor(Face.INK);
        editor=new Editor(this,this);
        face=editor.face;
        root.addView(editor,new FrameLayout.LayoutParams(-1,-1));
        root.setOnApplyWindowInsetsListener((v,insets)->{
            if(Build.VERSION.SDK_INT>=30){
                Insets safe=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                v.setPadding(safe.left,safe.top,safe.right,safe.bottom);
            }else v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
            return insets;
        });
        editor.video.setSurfaceTextureListener(this);
        setContentView(root);root.requestApplyInsets();
        String path=null;
        if(state!=null){
            face.mode=state.getInt("mode",0);
            int[] saved=state.getIntArray("levels");
            if(saved!=null&&saved.length==levels.length)System.arraycopy(saved,0,levels,0,levels.length);
            face.power=levels[face.mode];path=state.getString("uri");
        }
        load(path==null?null:Uri.parse(path),state);
    }
    @Override protected void onSaveInstanceState(Bundle state){
        state.putInt("mode",face.mode);state.putIntArray("levels",levels);
        state.putInt("pos",face.position);state.putBoolean("audio",face.sound);state.putBoolean("playing",face.playing);
        if(clip!=null&&!clip.demo())state.putString("uri",clip.uri.toString());
        super.onSaveInstanceState(state);
    }
    @Override protected void onResume(){
        super.onResume();foreground=true;ui.removeCallbacks(tick);ui.post(tick);
        connect();playback();
    }
    @Override protected void onPause(){
        foreground=false;ui.removeCallbacks(tick);playback();super.onPause();
    }
    @Override protected void onStop(){disconnect();super.onStop();}
    @Override protected void onDestroy(){
        destroyed=true;loadId++;disconnect();io.shutdownNow();
        if(job!=null)job.cancelled=true;
        if(sheet!=null)sheet.dismiss();
        super.onDestroy();
    }
    private void connect(){
        if(!foreground||loading||job!=null||preview!=null||clip==null||destroyed||!editor.video.isAvailable())return;
        TextureView view=editor.video;
        preview=new Preview(this);
        preview.open(getApplicationContext(),clip,view.getSurfaceTexture(),view.getWidth(),view.getHeight(),face.position,
            face.bypass?-1:face.mode,face.power*.01f,face.playing&&sheet==null,face.sound);
    }
    private void disconnect(){
        ready=false;
        if(preview!=null){preview.close();preview=null;}
    }
    @Override public void onSurfaceTextureAvailable(SurfaceTexture s,int w,int h){connect();}
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture s,int w,int h){if(preview!=null)preview.resize(w,h);}
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture s){disconnect();return true;}
    @Override public void onSurfaceTextureUpdated(SurfaceTexture s){}
    private void load(Uri uri,Bundle state){
        int request=++loadId;loading=true;
        disconnect();
        io.execute(()->{
            try{
                Clip next=Clip.inspect(getApplicationContext(),uri);
                if(next.hdr)throw new UnsupportedOperationException();
                ui.post(()->{
                    if(destroyed||request!=loadId)return;
                    loading=false;clip=next;
                    face.duration=(int)Math.min(Integer.MAX_VALUE,clip.durationUs/1000);
                    face.position=state!=null?state.getInt("pos",0):0;
                    face.sound=clip.audio>=0&&(state==null||state.getBoolean("audio",true));
                    face.playing=state==null||state.getBoolean("playing",true);
                    face.bypass=false;
                    editor.clip(clip);editor.post(this::connect);
                });
            }catch(Exception e){
                ui.post(()->{
                    if(destroyed||request!=loadId)return;
                    loading=false;
                    notifyText(e instanceof UnsupportedOperationException?"Для этой версии нужен ролик SDR. HDR пока не поддерживается.":"Не удалось открыть ролик. Попробуйте выбрать другой файл.");
                    if(clip==null&&uri!=null)load(null,null);
                    else connect();
                });
            }
        });
    }
    @Override public void prepared(Preview p,int duration){
        if(p!=preview)return;
        ready=true;
        if(duration>0)face.duration=duration;
        if(clip.durationUs<=0)clip.durationUs=(long)duration*1000;
        editor.update();playback();
    }
    @Override public void thumbs(Preview p,Bitmap[] samples){
        if(preview==p)editor.samples(samples);
    }
    @Override public void error(Preview p){
        if(p!=preview)return;
        disconnect();
        if(!foreground)return;
        if(!clip.demo()){
            notifyText("Телефон не смог воспроизвести это видео. Попробуйте MP4 с H.264.");
            load(null,null);
        }else notifyText("Не удалось запустить демо. Выберите своё видео.");
    }
    private void playback(){
        boolean run=face.playing&&foreground&&sheet==null&&job==null;
        if(preview!=null)preview.playback(run,face.sound);
        editor.setKeepScreenOn(foreground&&(job!=null||run&&clip!=null&&!clip.demo()));
    }
    private void filter(){
        if(preview!=null)preview.filter(face.bypass?-1:face.mode,face.power*.01f);
        editor.update();
    }
    @Override public void adjust(int value){
        face.bypass=false;levels[face.mode]=face.power=value;filter();
    }
    @Override public void scrub(int value,boolean drag){
        if(!ready||preview==null)return;
        face.position=value;editor.invalidate();
        preview.seek(Math.min(value,Math.max(0,face.duration-1)),drag);
    }
    @Override public void press(int id){
        if(job!=null||sheet!=null)return;
        if(id==Face.PICK){
            Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("video/*").addCategory(Intent.CATEGORY_OPENABLE);
            pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            try{startActivityForResult(pick,PICK_VIDEO);}catch(ActivityNotFoundException e){notifyText("Не найдено приложение выбора файлов.");}
            return;
        }
        if(id>=Face.FIRST){
            face.mode=id-Face.FIRST;face.power=levels[face.mode];face.bypass=false;filter();return;
        }
        if(id==Face.COMPARE){face.bypass=!face.bypass;filter();return;}
        if(!ready){notifyText("Видео ещё загружается");return;}
        if(id==Face.PLAY){face.playing=!face.playing;playback();editor.update();}
        if(id==Face.SOUND){
            if(!face.hasSound){notifyText("У этого видео нет звуковой дорожки");return;}
            face.sound=!face.sound;playback();editor.update();
        }
        if(id==Face.EXPORT)confirm();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==PICK_VIDEO&&result==RESULT_OK&&data!=null&&data.getData()!=null){
            Uri uri=data.getData();
            if("content".equals(uri.getScheme()))load(uri,null);
        }
    }
    private void notifyText(String text){
        if(toast!=null)toast.cancel();
        toast=Toast.makeText(this,text,Toast.LENGTH_LONG);toast.show();
    }
    private void confirm(){
        if(face.bypass||face.power==0){notifyText("Выберите эффект и увеличьте его силу перед экспортом.");return;}
        int[] size=Export.dimensions(clip);
        boolean unsupported=face.sound&&!clip.aac;
        String audio=unsupported?"У этой дорожки другой формат. В тестовой версии со звуком сохраняются только видео с AAC.":face.sound?"Исходный звук AAC":"Без звука";
        String info=Face.NAMES[face.mode]+"  ·  "+face.power+"%\nMP4  ·  "+size[0]+" × "+size[1]+"  ·  "+Face.clock(face.duration)+"\n"+audio;
        panel(clip.demo()?"Экспорт демо":"Экспорт видео",info,unsupported?"Сохранить без звука":"Сохранить в галерею","Отмена",this::startExport,false);
    }
    private void startExport(){
        disconnect();
        job=new Export(this,clip,face.mode,face.power*.01f,face.sound,new Export.Listener(){
            public void progress(int value){
                if(destroyed||job==null||job.cancelled)return;
                progress.setProgress(value);
                message.setText(value+"%   ·   Оставьте приложение открытым");
            }
            public void done(Uri result,String error){
                job=null;
                if(destroyed)return;
                if(sheet!=null)sheet.dismiss();
                if(result!=null){face.playing=false;editor.update();}
                connect();
                if(result!=null){
                    panel("Видео сохранено","Галерея  ·  Movies / Cinema Maker","Открыть видео","Готово",()->{
                        Intent view=new Intent(Intent.ACTION_VIEW).setDataAndType(result,"video/mp4").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        try{startActivity(view);}catch(ActivityNotFoundException e){notifyText("Откройте видео через галерею.");}
                    },false);
                }else if(error!=null)panel("Экспорт прерван",error,"Закрыть",null,()->{},false);
                playback();
            }
        });
        panel("Сохраняю видео","0%   ·   Оставьте приложение открытым",null,"Отменить экспорт",null,true);
        playback();
        new Thread(job,"Cinema Export").start();
    }
    private int dp(int d){return Math.round(getResources().getDisplayMetrics().density*d);}
    private GradientDrawable rounded(int c,int radius){
        GradientDrawable g=new GradientDrawable();g.setColor(c);g.setCornerRadius(dp(radius));return g;
    }
    private TextView caption(String t,int size,int color,boolean bold){
        TextView v=new TextView(this);
        v.setText(t);v.setTextSize(size);v.setTextColor(color);v.setGravity(Gravity.CENTER);
        if(bold)v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        return v;
    }
    private void panel(String title,String subtitle,String yes,String no,Runnable action,boolean busy){
        Dialog d=new Dialog(this);
        sheet=d;d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout body=new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(20),dp(25),dp(20),dp(12));
        body.setBackground(rounded(0xff202126,24));
        body.addView(caption(title,21,Face.WHITE,true),-1,-2);
        message=caption(subtitle,14,Face.MUTED,false);
        message.setPadding(0,dp(12),0,dp(22));message.setLineSpacing(dp(4),1);
        body.addView(message,-1,-2);
        if(busy){
            progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
            progress.setMax(100);
            body.addView(progress,-1,dp(15));
        }
        if(yes!=null){
            TextView primary=caption(yes,15,Face.INK,true);
            primary.setBackground(rounded(Face.LIME,25));
            primary.setOnClickListener(v->{d.dismiss();action.run();});
            primary.setFocusable(true);
            body.addView(primary,-1,dp(50));
        }
        if(no!=null){
            TextView secondary=caption(no,14,Face.WHITE,true);
            secondary.setOnClickListener(v->{
                if(busy&&job!=null){
                    job.cancelled=true;secondary.setEnabled(false);message.setText("Отмена…");
                }else d.dismiss();
            });
            secondary.setFocusable(true);
            body.addView(secondary,-1,dp(52));
        }
        d.setContentView(body);d.setCancelable(!busy);
        d.setOnDismissListener(dialog->{if(sheet==d){sheet=null;playback();}});
        Window window=d.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setDimAmount(.67f);
        d.show();
        window.setLayout(Math.min(dp(368),getResources().getDisplayMetrics().widthPixels-dp(40)),-2);
        playback();
    }
}