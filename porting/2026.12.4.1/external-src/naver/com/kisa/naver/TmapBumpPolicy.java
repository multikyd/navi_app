package com.kisa.naver;

import java.util.*;

/** Spatial policy; no Android, sockets, native DTOs, GPS writes or persisted positions. */
public final class TmapBumpPolicy {
  public static final class Point {
    public final double lat,lon;
    public Point(double a,double b){lat=a;lon=b;}
  }
  public static final class Bump {
    public final String id;public final Point location;public final double sourceDistance;
    public Bump(String key,double a,double b,double d){id=key;location=new Point(a,b);sourceDistance=d;}
  }
  public static final class Choice {
    public final Bump bump;public final double distance;
    Choice(Bump b,double d){bump=b;distance=d;}
  }
  public static final class Snapshot {
    public long elapsed;public boolean simulation,active;public Point origin;public double heading;
    public List<Bump> bumps=Collections.emptyList();
  }
  static final class Projection {
    double lateral=Double.POSITIVE_INFINITY,along,bearing;
  }
  final Map<String,Long> passed=new HashMap<>();
  List<Choice> previous=Collections.emptyList();Point last;
  public static double distance(Point a,Point b){double north=(b.lat-a.lat)*111195,east=(b.lon-a.lon)*111195*Math.cos(Math.toRadians((a.lat+b.lat)/2));return Math.hypot(east,north);}
  static double angle(double a,double b){return Math.abs(((a-b)%360+540)%360-180);}
  static double[] relative(Point a,double h,Point b){double n=(b.lat-a.lat)*111195,e=(b.lon-a.lon)*111195*Math.cos(Math.toRadians(a.lat)),r=Math.toRadians(h);return new double[]{n*Math.cos(r)+e*Math.sin(r),e*Math.cos(r)-n*Math.sin(r)};}
  static Projection project(List<Point> path,Point p,double min,double max){
    Projection out=new Projection();double along=0;
    for(int i=1;i<path.size();i++){Point a=path.get(i-1),b=path.get(i);double dy=(b.lat-a.lat)*111195,dx=(b.lon-a.lon)*111195*Math.cos(Math.toRadians(p.lat)),len=Math.hypot(dx,dy);
      if(len>0.01&&along+len>=min&&along<=max){double py=(p.lat-a.lat)*111195,px=(p.lon-a.lon)*111195*Math.cos(Math.toRadians(p.lat));double t=Math.max(0,Math.min(1,(px*dx+py*dy)/(len*len))),d=Math.hypot(px-dx*t,py-dy*t),at=along+len*t;
        if(at>=min&&at<=max&&d<out.lateral){out.lateral=d;out.along=at;out.bearing=(Math.toDegrees(Math.atan2(dx,dy))+360)%360;}}
      along+=len;
    }return out;
  }
  String key(Bump b){return Math.round(b.location.lat*100000)+":"+Math.round(b.location.lon*100000);}
  public synchronized List<Choice> select(Snapshot source,long now,Point here,double heading,boolean simulation,List<Point> path){
    if(last!=null&&distance(last,here)>100){passed.clear();previous=Collections.emptyList();}
    last=here;passed.entrySet().removeIf(e->now-e.getValue()>120000);
    for(Choice c:previous){double[] r=relative(here,heading,c.bump.location);if(distance(here,c.bump.location)<35&&r[0]<=2)passed.put(key(c.bump),now);}
    previous=Collections.emptyList();
    if(source==null||!source.active||source.simulation!=simulation||now-source.elapsed<0||now-source.elapsed>3000||source.origin==null||distance(source.origin,here)>35||!Double.isFinite(heading)||!Double.isFinite(source.heading)||angle(heading,source.heading)>40)return previous;
    boolean routed=path!=null&&path.size()>1;Projection current=routed?project(path,here,0,Double.MAX_VALUE):null;
    if(routed&&(current.lateral>20||angle(current.bearing,heading)>55))return previous;
    List<Choice> out=new ArrayList<>();
    for(Bump bump:source.bumps){if(passed.containsKey(key(bump))||!Double.isFinite(bump.sourceDistance)||bump.sourceDistance<=0||bump.sourceDistance>800)continue;
      double d;double[] r=relative(here,heading,bump.location);
      if(routed){Projection target=project(path,bump.location,Math.max(0,current.along-35),current.along+800);d=target.along-current.along;if(target.lateral>10)continue;
        // Tmap must agree on this stretch, not a different ramp or a parallel road.
        Projection origin=project(path,source.origin,Math.max(0,current.along-70),current.along+70);
        if(origin.lateral>15||Math.abs((target.along-origin.along)-bump.sourceDistance)>Math.max(25,bump.sourceDistance*.15))continue;
      }else{d=r[0];if(Math.abs(r[1])>10||d>300||Math.abs(distance(source.origin,bump.location)-bump.sourceDistance)>25)continue;}
      if(d<=2){if(distance(here,bump.location)<35)passed.put(key(bump),now);continue;}
      if(d>375)continue;
      boolean duplicate=false;for(Choice c:out)if(distance(c.bump.location,bump.location)<15){duplicate=true;break;}
      if(!duplicate)out.add(new Choice(bump,d));
    }
    out.sort(Comparator.comparingDouble(c->c.distance));previous=out;return out;
  }
}
