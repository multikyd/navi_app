package com.kisa.navermerge;
import java.util.*;
/** Conservative same-road matching. At ambiguous forks, wait for the next road match. */
public final class RoadMatcher {
 public static final class Projection {public double cross,along,length,bearing;public int segment;}
 public static final class Selection {
  public TileReader.Feature bump;public String roadId,key;public int direction;public double distance,bearing;
 }
 public static String id(TileReader.Feature f){return String.valueOf(f.properties.get("mid"));}
 public static int number(Map<String,Object> p,String key,int fallback){Object v=p.get(key);return v instanceof Number?((Number)v).intValue():fallback;}
 public static double bearing(double a,double b,double c,double d){double dy=Math.toRadians(c-a),dx=Math.toRadians(d-b)*Math.cos(Math.toRadians((a+c)/2));return (Math.toDegrees(Math.atan2(dx,dy))+360)%360;}
 public static double delta(double a,double b){return Math.abs((a-b+540)%360-180);}
 public static Projection project(double lat,double lon,double[][] points){Projection best=null;double cumulative=0;for(int i=1;i<points.length;i++){
  double scale=111195*Math.cos(Math.toRadians(lat));double ax=(points[i-1][1]-lon)*scale,ay=(points[i-1][0]-lat)*111195,bx=(points[i][1]-lon)*scale,by=(points[i][0]-lat)*111195;
  double vx=bx-ax,vy=by-ay,length=Math.hypot(vx,vy);if(length<0.05)continue;double t=Math.max(0,Math.min(1,-(ax*vx+ay*vy)/(length*length))),cross=Math.hypot(ax+t*vx,ay+t*vy);
  if(best==null||cross<best.cross){best=new Projection();best.cross=cross;best.along=cumulative+t*length;best.bearing=(Math.toDegrees(Math.atan2(vx,vy))+360)%360;best.segment=i-1;}cumulative+=length;
 }if(best!=null)best.length=cumulative;return best;}
 static boolean passable(TileReader.Feature road,int sign){int pct=number(road.properties,"pct",-1);return pct==1||(pct==2&&sign==1)||(pct==3&&sign==-1);}
 static int attachment(TileReader.Feature bump,String roadId){int n=Math.min(32,number(bump.properties,"lcnt",0));for(int i=0;i<n;i++)if(roadId.equals(String.valueOf(bump.properties.get("lmid"+i))))return number(bump.properties,"lasd"+i,-1);return -1;}
 static List<TileReader.Feature> continuations(TileReader.Feature road,int sign,List<TileReader.Feature> roads,Set<String> visited){
  String prefix=sign==1?"ecl":"scl";int count=number(road.properties,prefix+"cnt",0);Set<String> ids=new LinkedHashSet<>();for(int i=0;i<Math.min(32,count);i++){Object v=road.properties.get(prefix+"mid"+i);if(v!=null&&!visited.contains(v.toString()))ids.add(v.toString());}
  if(ids.size()!=1)return Collections.emptyList();String next=ids.iterator().next();List<TileReader.Feature> result=new ArrayList<>();for(TileReader.Feature r:roads)if(id(r).equals(next))result.add(r);return result;
 }
 public static Selection select(List<TileReader.Feature> roads,List<TileReader.Feature> bumps,double lat,double lon,double heading,Set<String> passed){
  if(!Double.isFinite(heading)||heading<0||heading>=360)return null;
  TileReader.Feature road=null;Projection pos=null;int sign=0;double score=Double.POSITIVE_INFINITY,second=Double.POSITIVE_INFINITY;String matchedId="";
  for(TileReader.Feature r:roads){if(r.type!=2||r.points==null)continue;Projection p=project(lat,lon,r.points);if(p==null||p.cross>18)continue;
   int s=delta(heading,p.bearing)<=delta(heading,p.bearing+180)?1:-1;double angle=delta(heading,p.bearing+(s==1?0:180));if(angle>45||!passable(r,s))continue;
   double value=p.cross+angle*0.1;if(value<score){if(!id(r).equals(matchedId))second=score;road=r;pos=p;sign=s;score=value;matchedId=id(r);}else if(!id(r).equals(matchedId))second=Math.min(second,value);
  }
  // Parallel roads too close to distinguish: do not guess the carriageway.
  if(road==null||second-score<2.5)return null;
  Selection best=null;Set<String> visited=new HashSet<>();double offset=-(sign==1?pos.along:pos.length-pos.along);int hops=0;
  while(road!=null&&hops++<12){String roadId=id(road);if(!visited.add(roadId))break;Projection rp=project(lat,lon,road.points);if(rp==null)break;
   for(TileReader.Feature b:bumps){if(number(b.properties,"t",-1)!=104)continue;int direction=attachment(b,roadId);if(direction!=0&&direction!=(sign==1?1:2))continue;
    Projection bp=project(b.lat,b.lon,road.points);if(bp==null||bp.cross>20)continue;double d=offset+(sign==1?bp.along:bp.length-bp.along);String key=id(b)+":"+sign;
    if(d<=1||d>300||passed.contains(key))continue;if(best==null||d<best.distance){best=new Selection();best.bump=b;best.roadId=roadId;best.key=key;best.direction=sign;best.distance=d;best.bearing=(bp.bearing+(sign==1?0:180))%360;}
   }
   offset+=rp.length;if(offset>=300)break;double[] end=road.points[sign==1?road.points.length-1:0];double exitBearing=sign==1?bearing(road.points[road.points.length-2][0],road.points[road.points.length-2][1],end[0],end[1]):bearing(road.points[1][0],road.points[1][1],end[0],end[1]);
   TileReader.Feature next=null;int nextSign=0;for(TileReader.Feature n:continuations(road,sign,roads,visited)){
    int last=n.points.length-1;double a=TileReader.distance(end[0],end[1],n.points[0][0],n.points[0][1]),b=TileReader.distance(end[0],end[1],n.points[last][0],n.points[last][1]);int s=a<=b?1:-1;
    if(Math.min(a,b)>8||!passable(n,s))continue;double angle=s==1?bearing(n.points[0][0],n.points[0][1],n.points[1][0],n.points[1][1]):bearing(n.points[last][0],n.points[last][1],n.points[last-1][0],n.points[last-1][1]);
    if(delta(exitBearing,angle)>45)continue;if(next!=null){next=null;break;}next=n;nextSign=s;
   }road=next;sign=nextSign;
  }return best;
 }
}
