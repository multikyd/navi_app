package com.kisa.navermerge;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Small bounded MVT reader; coordinate interpolation matches Naver TileExtensionsKt. */
public final class TileReader {
 public static final int SPEED_BUMP=104;
 public static final class Feature {
  public String layer,id; public int type; public double lat,lon; public double[][] points;
  public Map<String,Object> properties=new LinkedHashMap<>();
 }
 static final class P {
  final byte[] b; int i;
  P(byte[] b) { if(b.length>16*1024*1024)throw new IllegalArgumentException("MVT too large");this.b=b; }
  boolean more(){return i<b.length;}
  long v(){long n=0;for(int s=0;s<70;s+=7){if(i>=b.length)throw bad();int c=b[i++]&255;
    if(s==63&&(c&254)!=0)throw bad();n|=(long)(c&127)<<s;if((c&128)==0)return n;}throw bad();}
  int len(){long n=v();if(n<0||n>b.length-i)throw bad();return (int)n;}
  byte[] bytes(){int n=len();byte[] a=Arrays.copyOfRange(b,i,i+n);i+=n;return a;}
  String str(){return new String(bytes(),StandardCharsets.UTF_8);}
  void skip(int wire){switch(wire){case 0:v();break;case 1:fixed(8);break;case 2:int n=len();i+=n;break;case 5:fixed(4);break;default:throw bad();}}
  byte[] fixed(int n){if(n>b.length-i)throw bad();byte[] a=Arrays.copyOfRange(b,i,i+n);i+=n;return a;}
  IllegalArgumentException bad(){return new IllegalArgumentException("Malformed MVT at byte "+i);}
 }
 static Object value(byte[] bytes){P p=new P(bytes);Object result=null;while(p.more()){long tag=p.v();int f=(int)(tag>>>3),w=(int)(tag&7);if(f==0)throw p.bad();
  if(f==1&&w==2)result=p.str();
  else if(f==2&&w==5)result=ByteBuffer.wrap(p.fixed(4)).order(ByteOrder.LITTLE_ENDIAN).getFloat();
  else if(f==3&&w==1)result=ByteBuffer.wrap(p.fixed(8)).order(ByteOrder.LITTLE_ENDIAN).getDouble();
  else if(f>=4&&f<=7&&w==0){long v=p.v();if(f==6)result=(v>>>1)^-(v&1);else if(f==7)result=v!=0;else if(f==5&&v<0)result=Long.toUnsignedString(v);else result=v;}
  else p.skip(w);
 }return result;}
 static void uints(P p,int wire,List<Long> out){if(wire==0){out.add(p.v());return;}if(wire!=2)throw p.bad();P q=new P(p.bytes());while(q.more()){if(out.size()>1000000)throw q.bad();out.add(q.v());}}
 public static List<Feature> read(byte[] bytes,int tx,int ty,int zoom){if(zoom<0||zoom>22||tx<0||ty<0||tx>=(1<<zoom)||ty>=(1<<zoom))throw new IllegalArgumentException("Invalid tile index");
  List<Feature> out=new ArrayList<>();P p=new P(bytes);while(p.more()){long t=p.v();if((t>>>3)==0)throw p.bad();if(t==26)layer(p.bytes(),tx,ty,zoom,out);else p.skip((int)(t&7));}return out;}
 static void layer(byte[] bytes,int tx,int ty,int z,List<Feature> out){P p=new P(bytes);String name="";int extent=4096;
  List<String> keys=new ArrayList<>();List<Object> vals=new ArrayList<>();List<byte[]> fs=new ArrayList<>();
  while(p.more()){long t=p.v();if((t>>>3)==0)throw p.bad();if(t==10)name=p.str();else if(t==18){if(fs.size()>=100000)throw p.bad();fs.add(p.bytes());}
   else if(t==26)keys.add(p.str());else if(t==34)vals.add(value(p.bytes()));else if(t==40){long n=p.v();if(n<1||n>10000000)throw p.bad();extent=(int)n;}else p.skip((int)(t&7));}
  if(!name.equals("safety")&&!name.equals("link"))return;
  for(byte[] f:fs){Feature v=feature(f,name,keys,vals,extent,tx,ty,z);if(v!=null)out.add(v);}
 }
 static Feature feature(byte[] bytes,String layer,List<String> keys,List<Object> vals,int extent,int tx,int ty,int z){
  P p=new P(bytes);Feature f=new Feature();f.layer=layer;f.id="";List<Long> tags=new ArrayList<>(),geom=new ArrayList<>();
  while(p.more()){long t=p.v();int field=(int)(t>>>3),w=(int)(t&7);if(field==0)throw p.bad();if(t==8)f.id=Long.toUnsignedString(p.v());else if(field==2)uints(p,w,tags);else if(t==24)f.type=(int)p.v();else if(field==4)uints(p,w,geom);else p.skip(w);}
  if((tags.size()&1)!=0)throw p.bad();for(int i=0;i<tags.size();i+=2){long k=tags.get(i),v=tags.get(i+1);if(k<0||k>=keys.size()||v<0||v>=vals.size())throw p.bad();f.properties.put(keys.get((int)k),vals.get((int)v));}
  if(f.type!=1&&f.type!=2)return null;
  List<double[]> points=new ArrayList<>();long x=0,y=0;int moves=0;
  double north=tileLat(ty,z),south=tileLat(ty+1,z),west=tx/(double)(1<<z)*360-180;
  for(int i=0;i<geom.size();){long command=geom.get(i++);int code=(int)(command&7);long count=command>>>3;
   if(count==0||count>1000000)throw p.bad();if(code!=1&&code!=2)throw p.bad();if(code==1)moves++;
   if(count>(geom.size()-i)/2)throw p.bad();
   for(int j=0;j<count;j++){long dx=geom.get(i++),dy=geom.get(i++);x+=(dx>>>1)^-(dx&1);y+=(dy>>>1)^-(dy&1);
    double lat=north+(south-north)*(y/(double)extent),lon=west+(360.0/(1<<z))*(x/(double)extent);
    if(!Double.isFinite(lat)||!Double.isFinite(lon)||Math.abs(lat)>90||Math.abs(lon)>180)throw p.bad();points.add(new double[]{lat,lon});}
  }
  if(moves!=1||(f.type==1&&points.size()!=1)||(f.type==2&&points.size()<2))return null;
  f.points=points.toArray(new double[0][]);f.lat=f.points[0][0];f.lon=f.points[0][1];return f;
 }

 public static int tileX(double lon,int z){return (int)Math.floor((lon+180)/360*(1<<z));}
 public static int tileY(double lat,int z){double r=Math.toRadians(lat);return (int)Math.floor((1-Math.log(Math.tan(r)+1/Math.cos(r))/Math.PI)/2*(1<<z));}
 public static double tileLat(int y,int z){return Math.toDegrees(Math.atan(Math.sinh(Math.PI*(1-2*y/(double)(1<<z)))));}
 public static double distance(double a,double b,double c,double d){double p=Math.toRadians(c-a),q=Math.toRadians(d-b);double h=Math.sin(p/2)*Math.sin(p/2)+Math.cos(Math.toRadians(a))*Math.cos(Math.toRadians(c))*Math.sin(q/2)*Math.sin(q/2);return 6371000*2*Math.asin(Math.sqrt(Math.min(1,h)));}
}
