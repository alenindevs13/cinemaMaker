#extension GL_OES_EGL_image_external : require
precision highp float;
varying highp vec2 uv;
uniform samplerExternalOES source;
uniform mat4 matrix;
uniform int rotation;
void main(){
    vec2 p=uv;
    if(rotation==90) p=vec2(1.-uv.y,uv.x);
    if(rotation==180) p=1.-uv;
    if(rotation==270) p=vec2(uv.y,1.-uv.x);
    gl_FragColor=texture2D(source,(matrix*vec4(p,0.,1.)).xy);
}