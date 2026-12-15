package ru.cinemamaker.studio;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaPlayer;
import android.net.Uri;
import java.io.IOException;

final class Clip {
    final Uri uri;
    int width, height, rotation, fps, video=-1, audio=-1;
    long durationUs;
    boolean aac, hdr;
    private Clip(Uri source){uri=source;}
    boolean demo(){return uri==null;}
    float aspect(){return (float)width/height;}
    static int val(MediaFormat f,String key,int fallback){
        try{return f.getInteger(key);}catch(Exception e){return fallback;}
    }
    static Clip inspect(Context ctx,Uri uri) throws IOException {
        Clip c=new Clip(uri);
        MediaExtractor ex=c.open(ctx);
        try{
            for(int i=0;i<ex.getTrackCount();i++){
                MediaFormat f=ex.getTrackFormat(i);
                String mime=f.getString(MediaFormat.KEY_MIME);
                if(mime==null) continue;
                if(mime.startsWith("video/") && c.video<0){
                    c.video=i;
                    c.width=f.getInteger(MediaFormat.KEY_WIDTH);
                    c.height=f.getInteger(MediaFormat.KEY_HEIGHT);
                    c.rotation=(val(f,MediaFormat.KEY_ROTATION,0)+360)%360;
                    if(c.rotation==90||c.rotation==270){
                        int temp=c.width;c.width=c.height;c.height=temp;
                    }
                    c.fps=Math.max(1,val(f,MediaFormat.KEY_FRAME_RATE,30));
                    c.durationUs=f.containsKey(MediaFormat.KEY_DURATION)?f.getLong(MediaFormat.KEY_DURATION):0;
                    int transfer=val(f,MediaFormat.KEY_COLOR_TRANSFER,0);
                    c.hdr=transfer==6||transfer==7;
                }
                if(mime.startsWith("audio/")&&c.audio<0){
                    c.audio=i;
                    c.aac=MediaFormat.MIMETYPE_AUDIO_AAC.equals(mime);
                }
            }
            if(c.video<0||c.width<2||c.height<2)throw new IOException("Missing video");
            return c;
        }finally{ex.release();}
    }
    MediaExtractor open(Context ctx)throws IOException{
        MediaExtractor ex=new MediaExtractor();
        try{
            if(demo()){
                try(AssetFileDescriptor fd=ctx.getResources().openRawResourceFd(R.raw.alpine)){
                    ex.setDataSource(fd.getFileDescriptor(),fd.getStartOffset(),fd.getLength());
                }
            }else ex.setDataSource(ctx,uri,null);
            return ex;
        }catch(IOException|RuntimeException e){ex.release();throw e;}
    }
    void attach(Context ctx,MediaPlayer mp)throws IOException{
        if(demo()){
            try(AssetFileDescriptor fd=ctx.getResources().openRawResourceFd(R.raw.alpine)){
                mp.setDataSource(fd.getFileDescriptor(),fd.getStartOffset(),fd.getLength());
            }
        }else mp.setDataSource(ctx,uri);
    }
    int[] scaled(int limit){
        double ratio=Math.min(1.,(double)limit/Math.max(width,height));
        return new int[]{Math.max(2,(int)Math.round(width*ratio/2)*2),Math.max(2,(int)Math.round(height*ratio/2)*2)};
    }
}