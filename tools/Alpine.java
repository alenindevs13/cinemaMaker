import java.awt.*;
import java.awt.geom.*;
import java.awt.image.*;
import java.io.*;
import java.util.Random;
import javax.imageio.ImageIO;

// Original motion study for the built-in sample. No external footage.
public class Alpine {
 static final int W=864,H=1080,N=210;
 static final double TAU=Math.PI*2;
 static final BufferedImage sky=new BufferedImage(W,H,BufferedImage.TYPE_INT_RGB);
 static final BufferedImage frame=new BufferedImage(W,H,BufferedImage.TYPE_3BYTE_BGR);
 static final BufferedImage[] layers=new BufferedImage[6];
 static final Random r=new Random(846);
 static double[] noise=new double[65536];
 static double sat(double x){return Math.min(1,Math.max(0,x));}
 static double mix(double a,double b,double t){return a+(b-a)*t;}
 static int blend(int a,int b,double t){
   t=sat(t);
   return (int)mix((a>>16)&255,(b>>16)&255,t)*65536+(int)mix((a>>8)&255,(b>>8)&255,t)*256+(int)mix(a&255,b&255,t);
 }
 static double n(double x,double y){
  int i=(int)Math.floor(x),j=(int)Math.floor(y);
  x-=i;y-=j;x*=x*(3-2*x);y*=y*(3-2*y);
  int k=i+j*311;
  return mix(mix(noise[k&65535],noise[(k+1)&65535],x),mix(noise[(k+311)&65535],noise[(k+312)&65535],x),y);
 }
 static double fb(double x,double y,int ct){
  double v=0,a=.5;for(int i=0;i<ct;i++){v+=a*n(x,y);a*=.55;x=x*2.08+15.2;y=y*2.08+30;}return v;
 }
 static void prepare(){
  for(int i=0;i<noise.length;i++)noise[i]=r.nextDouble()*2-1;
  for(int y=0;y<H;y++)for(int x=0;x<W;x++){
   double d=Math.hypot(x-541,y-394), v=y/610.;
   int c=v<.5?blend(0x30374E,0xCE7364,v*2):blend(0xCE7364,0xFFBB73,(v-.5)*2);
   double cloud=fb(x*.003,y*.021,6)+.25*fb(x*.002,y*.14,3);
   c=blend(c,0x582e43,.42*sat((cloud-.07)*1.9));
   c=blend(c,0xffb073,.65*Math.exp(-d*d/110000));
   c=blend(c,0xff8949,.63*Math.exp(-Math.abs(d-146)/36));
   c=blend(c,blend(0xfffcd3,0xffb65a,(y-260.)/295),sat(146-d));
   c=blend(c,0xff9865,sat((cloud-.25)*2)*.34);
   sky.setRGB(x,y,c);
  }
  int[] colors={0xAB625A,0x754459,0x49324A,0x272338,0x13182A,0x060B16};
  int[] fog={0xffad6a,0xff9861,0xd66a51,0x874157,0x493348,0x151428};
  for(int l=0;l<6;l++){
   BufferedImage lay=layers[l]=new BufferedImage(W+240,H,BufferedImage.TYPE_INT_ARGB);
   Graphics2D g=lay.createGraphics();
   for(int x=0;x<lay.getWidth();x++){
    double u=(x-120.)/W,side=(l%2==0?u:1-u);
    double h=573+l*85+99*Math.sin(side*3.4-.7)-130*side
      +105*fb(x*.0045,142.3*l+8.1,8)+35*fb(x*.011,30*l+7.7,6);
    if(l==0)h+=32;
    if(l==5)h-=94*Math.pow(side,3);
    int top=(int)h;
    double light=sat(.6-Math.abs(u-.62));
    for(int y=Math.max(top,0);y<H;y++){
     double f=(y-h)/(170+l*11);
     double ridge=fb((x+.53*y)*.022,y*.009+l*4,4);
     int c=blend(colors[l],fog[l],(.58*sat(f)+light*.45+ridge*.10)*(1-l*.08));
     lay.setRGB(x,y,0xff000000|c);
    }
    if(l>=3&&x%(l-1)==0){
      int t=(int)((3+r.nextDouble()*13)*(l-2)*(l==5?1.9:.7));
      g.setColor(new Color(colors[l]));
      for(int j=0;j<t;j++){
       int s=(int)(j*(.04+r.nextDouble()*.16));
       g.drawLine(x-s,top-t+j+1,x+s,top-t+j+1);
      }
    }
   }g.dispose();
  }
 }
 static void color(Graphics2D g,int c){g.setColor(new Color(c));}
 static void line(Graphics2D g,float w,int c,int x,int y,int X,int Y){
  color(g,c);g.setStroke(new BasicStroke(w,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));g.drawLine(x,y,X,Y);
 }
 static void bird(Graphics2D g,double x,double y,double s,double ph){
  AffineTransform old=g.getTransform();g.translate(x,y);g.scale(s,s);g.rotate(-.08);
  int k=(int)(7*Math.sin(ph)-2);
  Path2D p=new Path2D.Double();p.moveTo(-14,k);p.quadTo(-6,k-4,0,0);p.quadTo(5,k-6,14,k-3);p.quadTo(7,k-4,0,3);p.closePath();color(g,0x211c28);g.fill(p);g.setTransform(old);
 }
 static void cabin(Graphics2D g,double x,double y,double t){
  AffineTransform old=g.getTransform(); g.translate(x,y);g.rotate(-.17);
  int dark=0x100f19;
  line(g,9,dark,-39,1,39,1);
  for(int i:new int[]{-33,-20,20,33}){
   color(g,dark);g.fillOval(i-5,-8,10,10);
   color(g,0x574044);g.fillOval(i-2,-5,4,4);
  }
  line(g,5,dark,-28,3,-4,20);line(g,5,dark,28,3,4,20);
  g.rotate(.17+.017*Math.sin(TAU*2*t+.4));
  line(g,11,dark,0,13,19,32);line(g,10,dark,19,32,19,83);
  line(g,8,dark,19,83,4,98);line(g,2,0xa06050,23,33,23,80);
  line(g,3,dark,-1,18,-1,94);
  line(g,7,dark,-43,100,46,100);line(g,6,dark,7,92,42,99);
  g.translate(0,104);
  g.setPaint(new GradientPaint(-112,0,new Color(0x4D1020),112,0,new Color(0xff4626)));
  g.fillRoundRect(-115,0,230,161,49,49);
  color(g,0x130e18);g.fillRoundRect(-108,147,218,19,17,17);
  color(g,0x641022);g.fillRoundRect(-103,146,208,12,10,10);
  line(g,3,0xff8a4e,-89,2,90,2);
  g.setPaint(new GradientPaint(-100,9,new Color(0x110F1A),106,108,new Color(0x2C1B28)));
  g.fillRoundRect(-115,10,230,102,24,24);
  for(int[] ab:new int[][]{{-109,-68},{-61,4},{11,74},{81,109}}){
   int a=ab[0],b=ab[1];
   Shape s=new RoundRectangle2D.Double(a,18,b-a,86,7,7);
   Shape clip=g.getClip();g.clip(s);
   g.setPaint(new GradientPaint(0,24,new Color(a<0?0x202035:0x643748),0,99,new Color(a<0?0x99505a:0xf99857)));
   g.fill(s);color(g,0x241925);
   for(int i=a;i<=b;i++){
    int h=(int)(85+fb((i+t*130)*.037,11,4)*14);
    g.drawLine(i,h,i,111);
   }
   line(g,2,dark,a,68,b,68);
   g.setColor(new Color(255,244,215,19));
   g.fillPolygon(new int[]{a+6,a+16,a+45,a+30},new int[]{18,18,104,104},4);
   g.setClip(clip);
  }
  line(g,2,0x48111b,7,110,7,154);line(g,1,0x6C141D,77,105,77,151);
  line(g,2,0xff793e,12,114,110,114);
  for(int i=0;i<3;i++)line(g,4,0xffb781,36+i*8,137,42+i*8,125);
  color(g,0x16121c);g.fillRoundRect(-85,163,168,5,4,4);
  g.setTransform(old);
 }
 static void draw(double t){
  Graphics2D g=frame.createGraphics();
  g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
  g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
  g.drawImage(sky,0,0,null);
  for(int l=0;l<6;l++)g.drawImage(layers[l],AffineTransform.getTranslateInstance(-120+Math.sin(TAU*t)*new int[]{4,9,13,19,31,58}[l],0),null);
  for(int i=0;i<7;i++){
   double u=(t+.08+i*.026)%1;
   bird(g,u*1240-188,356-145*u+Math.sin(i*17)*32+8*Math.cos(TAU*2*t+i),.42+.04*i,TAU*12*t+9*i);
  }
  line(g,2,0x28202a,-2,283,866,134);line(g,4,0x15121B,-2,305,866,156);
  for(int i=-1;i<2;i++){
   double x=287+1152*(t+i);
   if(x>-160&&x<W+160)cabin(g,x,305-(x+2)*149/868,t);
  }
  g.dispose();
  byte[] pixels=((DataBufferByte)frame.getRaster().getDataBuffer()).getData();
  for(int p=0;p<pixels.length;p+=3){
    int a=(r.nextInt(8)+r.nextInt(8)-7)/2;
    for(int i=p;i<p+3;i++)pixels[i]=(byte)Math.max(0,Math.min(255,(pixels[i]&255)+a));
  }
 }
 public static void main(String[] args)throws Exception{
  prepare();
  if(args.length>0){draw(.05);ImageIO.write(frame,"png",new File("build/alpine.png"));return;}
  OutputStream out=new BufferedOutputStream(new FileOutputStream(FileDescriptor.out),1<<22);
  for(int i=0;i<N;i++){draw(i/(double)N);out.write(((DataBufferByte)frame.getRaster().getDataBuffer()).getData());}
  out.flush();
 }
}
