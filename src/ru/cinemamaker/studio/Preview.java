package ru.cinemamaker.studio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.os.*;
import android.view.Surface;
import android.util.Log;

final class Preview {
    interface Listener {
        void prepared(Preview p,int duration);
        void thumbs(Preview p,Bitmap[] samples);
        void error(Preview p);
    }
    private final HandlerThread thread=new HandlerThread("Cinema Preview");
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final Handler work;
    private final Listener listener;
    private final Stage stage=new Stage();
    private MediaPlayer mp;
    private Surface out;
    private boolean ready, sampled,playing, sound, scrubbing;
    private int mode,w,h,from,frames;
    private float power;
    volatile int position;
    private volatile boolean ended;
    Preview(Listener l){listener=l;thread.start();work=new Handler(thread.getLooper());}
    void open(Context ctx,Clip clip,SurfaceTexture surface,int width,int height,int start,int effect,float amount,boolean play,boolean audio){
        work.post(()->{
            if(ended)return;
            w=width;h=height;mode=effect;power=amount;playing=play;sound=audio;from=start;
            try{
                int[] size=clip.scaled(1280);
                out=new Surface(surface);
                stage.open(ctx,out,size[0],size[1],0,false);
                stage.frames.setOnFrameAvailableListener(st->{
                    if(ended||mp==null)return;
                    try{
                        int at=ready?mp.getCurrentPosition():0;
                        stage.update(at*1000L,true);
                        if(!scrubbing)position=at;
                        frames++;
                        if(!sampled && (frames>=13 || !playing || (ready&&mp.getDuration()<550))){
                            Bitmap[] b=stage.samples();sampled=true;ui.post(()->listener.thumbs(this,b));
                        }
                        render();
                    }catch(RuntimeException e){fail(e);}
                },work);
                mp=new MediaPlayer();
                mp.setOnErrorListener((player,what,extra)->{fail(new IllegalStateException("Media "+what+" / "+extra));return true;});
                mp.setOnPreparedListener(player->{
                    if(ended)return;
                    try{
                        ready=true;
                        int d=player.getDuration();
                        if(from>0||!playing)player.seekTo(Math.min(from,Math.max(0,d-1)),MediaPlayer.SEEK_CLOSEST);
                        sync();
                        ui.post(()->listener.prepared(this,d));
                    }catch(RuntimeException e){fail(e);}
                });
                mp.setSurface(stage.input);clip.attach(ctx,mp);
                mp.setLooping(true);mp.prepareAsync();
            }catch(Exception e){fail(e);}
        });
    }
    void resize(int width,int height){work.post(()->{w=width;h=height;render();});}
    void filter(int effect,float amount){work.post(()->{mode=effect;power=amount;render();});}
    void playback(boolean play,boolean audio){work.post(()->{playing=play;sound=audio;sync();});}
    void seek(int ms,boolean dragging){
        work.post(()->{
            if(ended||!ready)return;
            try{
                scrubbing=dragging;
                sync();
                stage.reset();
                position=ms;
                mp.seekTo(ms,MediaPlayer.SEEK_CLOSEST);
            }catch(RuntimeException e){fail(e);}
        });
    }
    private void sync(){
        if(!ready||ended)return;
        try{
            float volume=sound?1f:0f;
            mp.setVolume(volume,volume);
            if(playing&&!scrubbing){if(!mp.isPlaying())mp.start();}
            else if(mp.isPlaying())mp.pause();
        }catch(RuntimeException e){fail(e);}
    }
    private void render(){
        if(!ended)try{stage.draw(w,h,mode,power,false);}catch(RuntimeException e){fail(e);}
    }
    private void fail(Exception e){
        if(!ended){Log.e("Cinema","Preview",e);close();ui.post(()->listener.error(this));}
    }
    synchronized void close(){
        if(ended)return;
        ended=true;
        work.post(()->{
            try{if(mp!=null)mp.release();}
            finally{
                try{stage.close();}finally{
                    if(out!=null)out.release();
                    thread.quitSafely();
                }
            }
        });
    }
}