package ru.cinemamaker.studio;

import android.content.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.util.Log;
import android.view.Surface;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;
import static android.media.MediaCodec.*;

final class Export implements Runnable {
    interface Listener {
        void progress(int percent);
        void done(Uri result, String error);
    }
    private final Context ctx;
    private final Clip clip;
    private final boolean withAudio;
    private final int mode;
    private final float power;
    private final Listener listener;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final HandlerThread callbacks=new HandlerThread("Cinema Frames");
    private final Semaphore frames=new Semaphore(0);
    private final Stage stage=new Stage();
    private MediaExtractor source,music;
    private MediaCodec enc,dec;
    private MediaMuxer mux;
    private Surface encoderSurface;
    private int width,height,outVideo=-1,outAudio=-1,lastPercent=-1;
    private long base, lastVideo=-1, audioTime=-1;
    private boolean ended;
    volatile boolean cancelled;
    private final BufferInfo compressed=new BufferInfo();
    private final BufferInfo audioInfo=new BufferInfo();
    private ByteBuffer audio;
    Export(Context c,Clip file,int effect,float strength,boolean sound,Listener l){
        ctx=c.getApplicationContext();clip=file;mode=effect;power=strength;
        withAudio=sound&&clip.aac;listener=l;
    }
    private void check(){
        if(cancelled)throw new CancellationException();
    }
    @Override public void run(){
        Uri dest=null;String error=null;
        ContentResolver resolver=ctx.getContentResolver();
        try{
            ContentValues row=new ContentValues();
            String date=new SimpleDateFormat("yyyyMMdd_HHmmss_SSS",Locale.US).format(new Date());
            row.put(MediaStore.Video.Media.DISPLAY_NAME,"Cinema_"+date+".mp4");
            row.put(MediaStore.Video.Media.MIME_TYPE,"video/mp4");
            row.put(MediaStore.Video.Media.RELATIVE_PATH,"Movies/Cinema Maker");
            row.put(MediaStore.Video.Media.IS_PENDING,1);
            dest=resolver.insert(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),row);
            if(dest==null)throw new IOException("MediaStore unavailable");
            try(ParcelFileDescriptor file=resolver.openFileDescriptor(dest,"rw")){
                if(file==null)throw new IOException("File unavailable");
                try{
                    mux=new MediaMuxer(file.getFileDescriptor(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
                    setup();
                    encode();
                    check();
                    if(lastVideo<0||outVideo<0)throw new IOException("Empty output");
                    mux.stop();
                }finally{cleanup();}
            }
            check();
            row.clear();row.put(MediaStore.Video.Media.IS_PENDING,0);
            if(resolver.update(dest,row,null,null)!=1)throw new IOException("Publish failed");
        }catch(Exception e){
            if(!cancelled){
                Log.e("Cinema","Export",e);
                error=e instanceof IOException?"Не удалось записать MP4. Проверьте свободное место и доступность исходника.":"Не удалось обработать видео. Попробуйте ролик MP4 в формате H.264.";
            }
            if(dest!=null)try{resolver.delete(dest,null,null);}catch(Exception ignored){}
            dest=null;
        }
        Uri result=dest;String message=error;
        ui.post(()->listener.done(result,message));
    }
    static int[] dimensions(Clip clip){
        int max=Math.max(clip.width,clip.height),min=Math.min(clip.width,clip.height);
        return clip.scaled(Math.min(1920,(int)(max*Math.min(1.,1080./min))));
    }
    private void setup()throws Exception{
        check();source=clip.open(ctx);source.selectTrack(clip.video);
        long videoStart=Math.max(0,source.getSampleTime());
        base=videoStart;
        if(withAudio){
            music=clip.open(ctx);music.selectTrack(clip.audio);
            if(music.getSampleTime()>=0)base=Math.min(base,music.getSampleTime());
            audio=ByteBuffer.allocateDirect(512*1024);
        }
        int[] size=dimensions(clip);
        width=size[0];height=size[1];
        int fps=Math.min(60,clip.fps);
        MediaFormat out=MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC,width,height);
        out.setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
        out.setInteger(MediaFormat.KEY_BIT_RATE,(int)Math.min(26000000,Math.max(1800000,width*height*(double)fps*.205)));
        out.setInteger(MediaFormat.KEY_FRAME_RATE,fps);
        out.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,1);
        out.setInteger(MediaFormat.KEY_COLOR_STANDARD,MediaFormat.COLOR_STANDARD_BT709);
        out.setInteger(MediaFormat.KEY_COLOR_TRANSFER,MediaFormat.COLOR_TRANSFER_SDR_VIDEO);
        out.setInteger(MediaFormat.KEY_COLOR_RANGE,MediaFormat.COLOR_RANGE_LIMITED);
        enc=MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC);
        enc.configure(out,null,null,CONFIGURE_FLAG_ENCODE);
        encoderSurface=enc.createInputSurface();enc.start();
        stage.open(ctx,encoderSurface,width,height,clip.rotation,true);
        callbacks.start();
        stage.frames.setOnFrameAvailableListener(st->frames.release(),new Handler(callbacks.getLooper()));
        MediaFormat in=source.getTrackFormat(clip.video);
        in.setInteger(MediaFormat.KEY_ROTATION,0);
        in.setInteger(MediaFormat.KEY_ALLOW_FRAME_DROP,0);
        dec=MediaCodec.createDecoderByType(in.getString(MediaFormat.KEY_MIME));
        dec.configure(in,stage.input,null,0);dec.start();
    }
    private void encode()throws Exception{
        boolean fed=false,finished=false;
        BufferInfo info=new BufferInfo();
        long active=SystemClock.elapsedRealtime();
        while(!ended){
            check();
            if(SystemClock.elapsedRealtime()-active>30000)throw new IOException("Codec timed out");
            if(!fed){
                int input=dec.dequeueInputBuffer(3000);
                if(input>=0){
                    ByteBuffer b=dec.getInputBuffer(input);
                    b.clear();
                    int bytes=source.readSampleData(b,0);
                    if(bytes<0){
                        dec.queueInputBuffer(input,0,0,0,BUFFER_FLAG_END_OF_STREAM);
                        fed=true;
                    }else{
                        dec.queueInputBuffer(input,0,bytes,source.getSampleTime(),0);
                        source.advance();
                    }
                }
            }
            drain(finished?12000:0);
            if(finished)continue;
            int id=dec.dequeueOutputBuffer(info,8000);
            if(id<0)continue;
            active=SystemClock.elapsedRealtime();
            long pts=Math.max(0,info.presentationTimeUs-base);
            boolean valid=info.size>0 && (info.flags&BUFFER_FLAG_CODEC_CONFIG)==0 && pts>lastVideo;
            dec.releaseOutputBuffer(id,valid);
            if(valid){
                if(!frames.tryAcquire(6,TimeUnit.SECONDS))throw new IOException("Frame timeout");
                check();
                stage.update(pts,mode==0);
                stage.draw(width,height,mode,power,true);
                lastVideo=pts;
                drain(0);
                long total=clip.durationUs;
                int percent=(int)Math.min(99,total>0?(100L*pts/total):0);
                if(percent!=lastPercent){
                    lastPercent=percent;ui.post(()->listener.progress(percent));
                }
            }
            if((info.flags&BUFFER_FLAG_END_OF_STREAM)!=0){
                finished=true;enc.signalEndOfInputStream();
            }
        }
        long end=Math.max(clip.durationUs,lastVideo+1000000L/clip.fps);
        writeAudio(end);
    }
    private void drain(long timeout)throws IOException{
        while(!ended){
            check();
            int id=enc.dequeueOutputBuffer(compressed,timeout);timeout=0;
            if(id==INFO_TRY_AGAIN_LATER)return;
            if(id==INFO_OUTPUT_FORMAT_CHANGED){
                outVideo=mux.addTrack(enc.getOutputFormat());
                if(music!=null)outAudio=mux.addTrack(music.getTrackFormat(clip.audio));
                mux.start();
            }
            if(id<0)continue;
            try{
                if(compressed.size>0 && (compressed.flags&BUFFER_FLAG_CODEC_CONFIG)==0){
                    ByteBuffer data=enc.getOutputBuffer(id);
                    data.position(compressed.offset);
                    data.limit(compressed.offset+compressed.size);
                    mux.writeSampleData(outVideo,data,compressed);
                    writeAudio(compressed.presentationTimeUs);
                }
                ended=(compressed.flags&BUFFER_FLAG_END_OF_STREAM)!=0;
            }finally{enc.releaseOutputBuffer(id,false);}
        }
    }
    private void writeAudio(long until)throws IOException{
        if(music==null||outAudio<0)return;
        while(music.getSampleTrackIndex()>=0){
            check();
            long pts=music.getSampleTime()-base;
            if(pts>until)break;
            if(pts>audioTime){
                audio.clear();
                int n=music.readSampleData(audio,0);if(n<0)break;
                audioInfo.set(0,n,pts,BUFFER_FLAG_KEY_FRAME);
                mux.writeSampleData(outAudio,audio,audioInfo);
                audioTime=pts;
            }
            if(!music.advance())break;
        }
    }
    private void cleanup(){
        if(dec!=null)try{dec.release();}catch(Exception ignored){}
        try{stage.close();}catch(Exception ignored){}
        callbacks.quitSafely();
        if(encoderSurface!=null)encoderSurface.release();
        if(enc!=null)try{enc.release();}catch(Exception ignored){}
        if(source!=null)source.release();
        if(music!=null)music.release();
        if(mux!=null)try{mux.release();}catch(Exception ignored){}
    }
}