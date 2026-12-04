package com.kisa.naverroute;
import java.io.*;import java.util.*;import org.json.*;
/** The selected route's posted limit, never the traffic's average speed. */
final class RouteSpeeds {
 static final class Span {double from,to;int speed;Span(double a,double b,int s){from=a;to=b;speed=s;}}
 static void apply(EngineImporter.Container out,JSONObject route,EngineImporter.Shape shape,ArrayList<Double> positions,int[] distances)throws Exception{
  JSONArray links=route.optJSONArray("links");if(links==null)return;ArrayList<Span> spans=new ArrayList<>();
  for(int i=0;i<links.length();i++){JSONObject link=links.getJSONObject(i);int start=link.optInt("pointIndex",-1),end=start+link.optInt("pointCount",0)-1,speed=link.optInt("maxSpeed",0);
   if(speed<=0)continue;EngineImporter.require(start>=0&&end>start&&end<shape.originalToPoint.length&&speed<=200,"Selected route speed bounds");
   spans.add(new Span(shape.points.get(shape.originalToPoint[start]).s,shape.points.get(shape.originalToPoint[end]).s,speed));
  }
  if(spans.isEmpty())return;spans.sort(Comparator.comparingDouble(s->s.from));for(int i=1;i<spans.size();i++)EngineImporter.require(spans.get(i).from>=spans.get(i-1).to-.01,"Overlapping selected route speeds");
  byte[] original=EngineImporter.required(out,"RO4");ByteArrayOutputStream rows=new ByteArrayOutputStream();int count=0,previous=0,span=0,overrides=0;
  for(int r=0;r<EngineImporter.u16(original,0);r++){byte[] source=Arrays.copyOfRange(original,8+r*20,28+r*20);int end=EngineImporter.u16(source,0),begin=previous;EngineImporter.require(end>=begin&&end<positions.size(),"Selected speed road bounds");
   while(begin<end){double mid=(positions.get(begin)+positions.get(begin+1))/2;while(span<spans.size()&&spans.get(span).to<=mid)span++;int speed=source[9]&255;
    if(span<spans.size()&&spans.get(span).from<=mid&&mid<spans.get(span).to)speed=spans.get(span).speed;
    int stop=begin+1;while(stop<end){double next=(positions.get(stop)+positions.get(stop+1))/2;int nextSpan=span;while(nextSpan<spans.size()&&spans.get(nextSpan).to<=next)nextSpan++;int nextSpeed=source[9]&255;if(nextSpan<spans.size()&&spans.get(nextSpan).from<=next&&next<spans.get(nextSpan).to)nextSpeed=spans.get(nextSpan).speed;if(nextSpeed!=speed||distances[stop+1]-distances[begin]>65535)break;stop++;}
    byte[] row=source.clone();EngineImporter.p16(row,0,stop);EngineImporter.p16(row,6,distances[stop]-distances[begin]);row[9]=(byte)speed;EngineImporter.add(rows,row);if(speed!=(source[9]&255))overrides++;count++;begin=stop;
   }previous=end;
  }
  EngineImporter.require(previous==positions.size()-1,"Selected speed coverage");out.blocks.put("RO4",EngineImporter.entry("RO4",count,3,rows.toByteArray()));RouteDiagnostics.event("route_speed_limits","rows="+count+" corrected_rows="+overrides+" selected_links="+spans.size());
 }
 private RouteSpeeds(){}
}
