package ru.cinemamaker.studio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.SurfaceTexture;
import android.opengl.*;
import android.view.Surface;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.IOException;
import java.nio.*;
import static android.opengl.GLES20.*;
import static android.opengl.EGL14.*;

// One GL context per surface. All entry points except the frame listener run on its owner thread.
final class Stage implements AutoCloseable {
    private static final int EXTERNAL=GLES11Ext.GL_TEXTURE_EXTERNAL_OES;
    private static final int EGL_RECORDABLE_ANDROID=0x3142;
    private static final java.util.concurrent.Semaphore gpu=new java.util.concurrent.Semaphore(1,true);
    private boolean acquired;
    private EGLDisplay display=EGL_NO_DISPLAY;
    private EGLContext context=EGL_NO_CONTEXT;
    private EGLSurface window=EGL_NO_SURFACE;
    private final FloatBuffer plane=ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer();
    private final float[] matrix=new float[16];
    private final TrailHistory trail=new TrailHistory();
    private final int[] textures=new int[2+TrailHistory.SLOTS], fb=new int[1];
    private final int[] samplers=new int[1+TrailHistory.ECHOES];
    private int camera,fx,curWidth,curHeight,rot;
    private int mat,camRot,modeLoc,strengthLoc,timeLoc,cropLoc;
    private long time=-1;
    SurfaceTexture frames;
    Surface input;

    private static String asset(Context ctx,int id)throws IOException{
        try(InputStream s=ctx.getResources().openRawResource(id);ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[2048];int n;
            while((n=s.read(buf))>0)out.write(buf,0,n);
            return out.toString("UTF-8");
        }
    }
    private static int shader(int type,String source){
        int id=glCreateShader(type);
        glShaderSource(id,source);glCompileShader(id);
        int[] status={0};glGetShaderiv(id,GL_COMPILE_STATUS,status,0);
        if(status[0]==0)throw new IllegalStateException(glGetShaderInfoLog(id));
        return id;
    }
    private static int program(String vertex,String fragment){
        int v=shader(GL_VERTEX_SHADER,vertex),f=shader(GL_FRAGMENT_SHADER,fragment);
        int id=glCreateProgram();glAttachShader(id,v);glAttachShader(id,f);
        glBindAttribLocation(id,0,"aPos");glLinkProgram(id);
        glDeleteShader(v);glDeleteShader(f);
        int[] status={0};glGetProgramiv(id,GL_LINK_STATUS,status,0);
        if(status[0]==0)throw new IllegalStateException(glGetProgramInfoLog(id));
        return id;
    }
    static void require(boolean good){
        if(!good)throw new IllegalStateException("EGL "+Integer.toHexString(eglGetError())+" GL "+Integer.toHexString(glGetError()));
    }
    void open(Context ctx,Surface output,int w,int h,int rotation,boolean record)throws IOException{
        try{
            acquired=gpu.tryAcquire(8,java.util.concurrent.TimeUnit.SECONDS);
        }catch(InterruptedException e){Thread.currentThread().interrupt();throw new IOException(e);}
        if(!acquired)throw new IOException("GL context is busy");
        curWidth=w;curHeight=h;rot=rotation;
        display=eglGetDisplay(EGL_DEFAULT_DISPLAY);
        int[] version=new int[2];
        require(display!=EGL_NO_DISPLAY && eglInitialize(display,version,0,version,1));
        int[] spec={EGL_RED_SIZE,8,EGL_GREEN_SIZE,8,EGL_BLUE_SIZE,8,EGL_ALPHA_SIZE,8,
            EGL_RENDERABLE_TYPE,EGL_OPENGL_ES2_BIT,EGL_SURFACE_TYPE,EGL_WINDOW_BIT,
            record?EGL_RECORDABLE_ANDROID:EGL_NONE,1,EGL_NONE};
        EGLConfig[] chosen=new EGLConfig[1];int[] total={0};
        require(eglChooseConfig(display,spec,0,chosen,0,1,total,0)&&total[0]>0);
        context=eglCreateContext(display,chosen[0],EGL_NO_CONTEXT,new int[]{EGL_CONTEXT_CLIENT_VERSION,2,EGL_NONE},0);
        require(context!=EGL_NO_CONTEXT);
        window=eglCreateWindowSurface(display,chosen[0],output,new int[]{EGL_NONE},0);
        require(window!=EGL_NO_SURFACE&&eglMakeCurrent(display,window,window,context));
        String vertex=asset(ctx,R.raw.vertex);
        camera=program(vertex,asset(ctx,R.raw.camera));
        fx=program(vertex,asset(ctx,R.raw.effects));
        mat=glGetUniformLocation(camera,"matrix");camRot=glGetUniformLocation(camera,"rotation");
        modeLoc=glGetUniformLocation(fx,"mode");strengthLoc=glGetUniformLocation(fx,"strength");
        timeLoc=glGetUniformLocation(fx,"time");cropLoc=glGetUniformLocation(fx,"crop");
        for(int i=0;i<samplers.length;i++)samplers[i]=glGetUniformLocation(fx,i==0?"tex":"prev"+i);
        plane.put(new float[]{-1,-1,1,-1,-1,1,1,1}).position(0);
        glEnableVertexAttribArray(0);
        glVertexAttribPointer(0,2,GL_FLOAT,false,0,plane);
        glDisable(GL_DITHER);
        glGenTextures(textures.length,textures,0);glGenFramebuffers(1,fb,0);
        for(int i=0;i<textures.length;i++){
            int t=i==0?EXTERNAL:GL_TEXTURE_2D;
            glBindTexture(t,textures[i]);
            glTexParameteri(t,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
            glTexParameteri(t,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
            glTexParameteri(t,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
            glTexParameteri(t,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
            if(i>0)glTexImage2D(t,0,GL_RGBA,i==1?w:w/2,i==1?h:h/2,0,GL_RGBA,GL_UNSIGNED_BYTE,null);
        }
        frames=new SurfaceTexture(textures[0]);input=new Surface(frames);
        require(glGetError()==GL_NO_ERROR);
    }
    void reset(){time=-1;trail.clear();}
    private void target(int texture,int w,int h){
        glBindFramebuffer(GL_FRAMEBUFFER,texture==0?0:fb[0]);
        if(texture!=0){
            glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,texture,0);
            require(glCheckFramebufferStatus(GL_FRAMEBUFFER)==GL_FRAMEBUFFER_COMPLETE);
        }
        glViewport(0,0,w,h);
    }
    private void filter(int mode,float strength,float sx,float sy){
        glUseProgram(fx);
        glUniform1i(modeLoc,mode);glUniform1f(strengthLoc,strength);
        glUniform1f(timeLoc,time/1000000f);glUniform2f(cropLoc,sx,sy);
        for(int i=0;i<samplers.length;i++){
            glActiveTexture(GL_TEXTURE0+i);
            int archived=(i==0||mode!=0)?-1:trail.find(time,i);
            int k=archived<0?1:2+archived;
            glBindTexture(GL_TEXTURE_2D,textures[k]);glUniform1i(samplers[i],i);
        }
        glDrawArrays(GL_TRIANGLE_STRIP,0,4);glActiveTexture(GL_TEXTURE0);
    }
    void update(long us,boolean history){
        frames.updateTexImage();
        frames.getTransformMatrix(matrix);
        if(us<0)us=frames.getTimestamp()/1000;
        if(us<time||us-time>500000)reset();
        int slot=history?trail.save(time):-1;
        if(slot>=0){
            target(textures[2+slot],curWidth/2,curHeight/2);
            filter(-1,0,1,1);
        }
        time=us;
        target(textures[1],curWidth,curHeight);
        glUseProgram(camera);glActiveTexture(GL_TEXTURE0);
        glBindTexture(EXTERNAL,textures[0]);
        glUniformMatrix4fv(mat,1,false,matrix,0);glUniform1i(camRot,rot);
        glDrawArrays(GL_TRIANGLE_STRIP,0,4);
        require(glGetError()==GL_NO_ERROR);
    }
    void draw(int w,int h,int mode,float power,boolean record){
        if(time<0||w<1||h<1)return;
        target(0,w,h);filter(mode,power,1,1);
        require(glGetError()==GL_NO_ERROR);
        if(record)require(EGLExt.eglPresentationTimeANDROID(display,window,time*1000L));
        require(eglSwapBuffers(display,window));
    }
    Bitmap[] samples(){
        int size=144;
        int[] t={0}; glGenTextures(1,t,0);glBindTexture(GL_TEXTURE_2D,t[0]);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
        glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,size,size,0,GL_RGBA,GL_UNSIGNED_BYTE,null);
        target(t[0],size,size);
        ByteBuffer pixels=ByteBuffer.allocateDirect(size*size*4).order(ByteOrder.nativeOrder());
        Bitmap[] result=new Bitmap[5];
        for(int i=0;i<5;i++){
            filter(i,1,Math.min(1f,curHeight/(float)curWidth),-Math.min(1f,curWidth/(float)curHeight));
            pixels.rewind();glReadPixels(0,0,size,size,GL_RGBA,GL_UNSIGNED_BYTE,pixels);
            Bitmap b=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);
            pixels.rewind();b.copyPixelsFromBuffer(pixels);result[i]=b;
        }
        glDeleteTextures(1,t,0);
        return result;
    }
    @Override public void close(){
        try{destroy();}finally{if(acquired){acquired=false;gpu.release();}}
    }
    private void destroy(){
        if(input!=null)input.release();
        if(frames!=null)frames.release();
        if(display!=EGL_NO_DISPLAY){
            eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
            if(window!=EGL_NO_SURFACE)eglDestroySurface(display,window);
            if(context!=EGL_NO_CONTEXT)eglDestroyContext(display,context);
            eglReleaseThread();eglTerminate(display);
        }
    }
}