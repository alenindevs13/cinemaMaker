precision highp float;
varying highp vec2 uv;
uniform sampler2D tex,prev1,prev2,prev3,prev4,prev5,prev6,prev7;
uniform float time,strength;
uniform int mode;
uniform vec2 crop;
float hash(vec2 p){
    vec3 a=fract(vec3(p.xyx)*.1031);
    a+=dot(a,a.yzx+33.33);
    return fract((a.x+a.y)*a.z);
}
float luma(vec3 x){return dot(x,vec3(.2126,.7152,.0722));}
// Negative contrast matte: old dark shapes only cover the uncovered, lighter
// background. The live silhouette stays crisp as the athlete crosses his trail.
vec3 ghost(vec3 base,vec3 live,vec3 old,float opacity){
    float y=luma(live);
    float shadow=y-luma(old);
    float matte=smoothstep(.024,.105,shadow)*smoothstep(.046,.145,y);
    return mix(base,old,matte*opacity);
}
void main(){
    vec2 p=(uv-.5)*crop+.5;
    vec3 c=texture2D(tex,p).rgb;
    vec3 f=c;
    if(mode==0){
        f=ghost(f,c,texture2D(prev7,p).rgb,.05);
        f=ghost(f,c,texture2D(prev6,p).rgb,.09);
        f=ghost(f,c,texture2D(prev5,p).rgb,.14);
        f=ghost(f,c,texture2D(prev4,p).rgb,.20);
        f=ghost(f,c,texture2D(prev3,p).rgb,.27);
        f=ghost(f,c,texture2D(prev2,p).rgb,.35);
        f=ghost(f,c,texture2D(prev1,p).rgb,.45);
    }else if(mode==1){
        float tick=floor(time*12.);
        float burst=step(.63,hash(vec2(floor(time*4.),5.)));
        float block=hash(vec2(tick,floor(p.y*18.)));
        float cut=step(.86,block);
        float dx=(block-.87)*cut*(.17+.59*burst);
        dx+=step(.96,hash(vec2(floor(p.y*83.),tick)))*.045;
        vec2 shift=vec2(.007+burst*.012+cut*.018,0.);
        vec2 q=p+vec2(dx,0.);
        f=vec3(texture2D(tex,q-shift).r,texture2D(tex,q).g,texture2D(tex,q+shift).b);
        f+=.04*cut+.024*sin(p.y*860.+tick);
    }else if(mode==2){
        float chroma=max(.001,c.r-min(c.g,c.b));
        float red=smoothstep(.045,.18,c.r-max(c.g,c.b));
        red*=smoothstep(.39,.68,chroma/max(.01,c.r));
        red*=1.-smoothstep(.12,.32,abs(c.g-c.b)/chroma);
        float y=luma(c);
        f=mix(vec3(clamp((y-.46)*1.12+.46,0.,1.)),c*vec3(1.09,.92,.92),red);
    }else if(mode==3){
        float y=dot(c,vec3(.30,.59,.11));
        float m=mix(y,smoothstep(.035,.955,y),.76);
        f=vec3(m);
    }else if(mode==4){
        float y=luma(c);
        f=mix(vec3(y),c,1.08);
        f=(f-.43)*1.095+.43;
        f+=mix(vec3(-.052,.038,.085),vec3(.1,.017,-.062),smoothstep(.1,.87,y));
        f=.055+.92*f;
        f*=1.-.52*dot(p-.5,p-.5);
        f+=(hash(floor(p*vec2(780.,978.))+floor(time*24.))-.5)*.064;
    }
    gl_FragColor=vec4(mix(c,clamp(f,0.,1.),strength),1.);
}