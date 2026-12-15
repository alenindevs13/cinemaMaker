"""Headless GLES2 smoke test using the Android SDK's SwiftShader."""
import os,ctypes as c,subprocess as sp,sys
from pathlib import Path
sdk=Path(os.environ.get('ANDROID_HOME',Path(os.environ['USERPROFILE'])/'AppData/Local/Android/Sdk'))
folder=sdk/'emulator/lib64/gles_swiftshader'
os.add_dll_directory(str(folder))
egl=c.WinDLL(str(folder/'libEGL.dll'))
gl=c.WinDLL(str(folder/'libGLESv2.dll'))
P,I,U,F=c.c_void_p,c.c_int,c.c_uint,c.c_float
def func(lib,name,restype,*types):
 f=getattr(lib,name);f.restype=restype;f.argtypes=types;return f
def attrs(*vals):return (I*(len(vals)+1))(*vals,0x3038)
def e(name,r,*args):return func(egl,"egl"+name,r,*args)
def g(name,r,*args):return func(gl,"gl"+name,r,*args)
d=e('GetDisplay',P,P)(None)
assert e('Initialize',U,P,P,P)(d,None,None)
cfg=P(); count=I()
assert e('ChooseConfig',U,P,P,P,I,P)(d,attrs(0x3024,8,0x3023,8,0x3022,8,0x3033,1,0x3040,4),c.byref(cfg),1,c.byref(count))
w,h=432,540
surf=e('CreatePbufferSurface',P,P,P,P)(d,cfg,attrs(0x3057,w,0x3056,h))
ctx=e('CreateContext',P,P,P,P,P)(d,cfg,None,attrs(0x3098,2))
assert e('MakeCurrent',U,P,P,P,P)(d,surf,surf,ctx)
print(g("GetString",c.c_char_p,U)(0x1F02))
def compile(name,typ):
 s=g('CreateShader',U,U)(typ)
 code=c.c_char_p(Path('res/raw/'+name+'.glsl').read_bytes())
 g('ShaderSource',None,U,I,P,P)(s,1,c.byref(code),None)
 g('CompileShader',None,U)(s)
 ok=I();g('GetShaderiv',None,U,U,P)(s,0x8B81,c.byref(ok))
 if not ok.value:
  log=c.create_string_buffer(4096);g('GetShaderInfoLog',None,U,I,P,P)(s,4096,None,log);raise RuntimeError(name+str(log.value))
 return s
def program(name):
 pr=g('CreateProgram',U)()
 for s in [compile('vertex',0x8B31),compile(name,0x8B30)]:g('AttachShader',None,U,U)(pr,s)
 g('BindAttribLocation',None,U,U,c.c_char_p)(pr,0,b'aPos')
 g('LinkProgram',None,U)(pr)
 ok=I();g('GetProgramiv',None,U,U,P)(pr,0x8B82,c.byref(ok))
 assert ok.value
 return pr
cam=program("camera")
fx=program("effects")
print("GLES 2 shader link passed")
g("UseProgram",None,U)(fx)
arr=(F*8)(-1,-1,1,-1,-1,1,1,1)
g("EnableVertexAttribArray",None,U)(0);g("VertexAttribPointer",None,U,I,U,U,I,P)(0,2,0x1406,0,0,arr)
def loc(v):return g("GetUniformLocation",I,U,c.c_char_p)(fx,v.encode())
def uni(v,x):g('Uniform1i',None,I,I)(loc(v),x)
def unf(v,x):g('Uniform1f',None,I,F)(loc(v),x)
frames=sp.check_output(['ffmpeg','-loglevel','error','-i','res/raw/alpine.mp4','-frames:v','23','-vf',f'scale={w}:{h}','-pix_fmt','rgba','-f','rawvideo','-'])
sz=w*h*4
tex=(U*8)();g('GenTextures',None,I,P)(8,tex)
for i in range(8):
 j=22-i*3
 buf=frames[j*sz:(j+1)*sz]
 g('ActiveTexture',None,U)(33984+i)
 g('BindTexture',None,U,U)(3553,tex[i])
 for k,v in [(10241,9729),(10240,9729),(10242,33071),(10243,33071)]:g('TexParameteri',None,U,U,I)(3553,k,v)
 g('TexImage2D',None,U,I,I,I,I,I,U,U,P)(3553,0,6408,w,h,0,6408,5121,buf)
 uni('tex' if i==0 else 'prev'+str(i),i)
g('Viewport',None,I,I,I,I)(0,0,w,h)
unf('time',22/30)
g('Uniform2f',None,I,F,F)(loc("crop"),1,1)
out=c.create_string_buffer(sz)
def render(mode,strength):
 uni("mode",mode);unf('strength',strength)
 g('DrawArrays',None,U,I,I)(5,0,4)
 g('ReadPixels',None,I,I,I,I,U,U,P)(0,0,w,h,6408,5121,out)
 assert not g('GetError',U)()
 return out.raw
def save(pixels,name):
 sp.run(['ffmpeg','-loglevel','error','-y','-s',f'{w}x{h}','-pixel_format','rgba','-f','rawvideo','-i','-','-frames:v','1','build/'+name+'.png'],input=pixels,check=True)
original=render(-1,0)
for i in range(5):
 assert render(i,0)==original
 result=render(i,1)
 if i==3:assert result[0::4]==result[1::4]==result[2::4]
 delta=sum(abs(a-b) for a,b in zip(original,result))/(w*h*3)
 print("Mode",i,"mean delta",round(delta,3))
 assert delta>0.3
 save(result,'filter'+str(i))
save(render(0,1),'hero')
# Isolate each echo on a bright surface and check the matte in both directions.
def flat(unit,gray):
 data=bytes([gray,gray,gray,255])*(w*h)
 g('ActiveTexture',None,U)(33984+unit)
 g('BindTexture',None,U,U)(3553,tex[unit])
 g('TexSubImage2D',None,U,I,I,I,I,I,U,U,P)(3553,0,0,0,w,h,6408,5121,data)
for i in range(8):flat(i,220)
assert render(0,1)==render(-1,0),'Stationary areas must be preserved'
for i,alpha in enumerate([.45,.35,.27,.20,.14,.09,.05],1):
 flat(i,20)
 assert abs(render(0,1)[0]-(220-200*alpha))<=1,'Incorrect opacity'
 flat(i,220)
flat(0,20)
assert render(0,1)==render(-1,0),'Bright history must not wash out live dark subjects'
print('Seven opacity levels, stationary background and foreground protection passed')