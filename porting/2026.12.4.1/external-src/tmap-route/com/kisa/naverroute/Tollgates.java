package com.kisa.naverroute;
import java.io.*;import java.util.*;import org.json.*;
/** Naver toll events encoded in the existing native TG4 / HL2 services. */
final class Tollgates {
 static boolean toll(int type){return type>=121&&type<=123;}
 static void apply(EngineImporter.Container out,JSONObject route,EngineImporter.Shape shape,ArrayList<Double> positions,ArrayList<int[]> guides)throws Exception{
  JSONArray source=route.optJSONArray("guides"),lanes=route.optJSONArray("lanes");TreeMap<Integer,JSONObject> chosen=new TreeMap<>();
  if(source!=null)for(int i=0;i<source.length();i++){JSONObject g=source.getJSONObject(i);if(!toll(g.optInt("type")))continue;int index=g.optInt("pointIndex",-1);EngineImporter.require(index>=0&&index<shape.originalToPoint.length,"Toll vertex bounds");int at=EngineImporter.nearest(positions,shape.points.get(shape.originalToPoint[index]).s);boolean represented=false;for(int[] gp:guides)if(gp[0]==at&&gp[1]==153){represented=true;break;}if(represented)chosen.put(at,g);}
  ByteArrayOutputStream tg=new ByteArrayOutputStream(),names=new ByteArrayOutputStream(),hl=new ByteArrayOutputStream(),laneNames=new ByteArrayOutputStream();int hlCount=0;
  for(Map.Entry<Integer,JSONObject> item:chosen.entrySet()){
   int at=item.getKey();JSONObject g=item.getValue();String name=g.optString("facility","").trim();if(name.isEmpty())name=g.optString("instructions","톨게이트").replaceAll("\\s*\\(.*\\)\\s*$","").trim();byte[] text=name.getBytes(EngineImporter.KOREAN);EngineImporter.require(text.length>0&&text.length<100&&names.size()+text.length+1<=65535,"Toll name bounds");
   int fee=g.optInt("tollFare",-1);EngineImporter.require(fee>=-1&&fee<=1000000,"Toll fee bounds");byte[] row=new byte[24];EngineImporter.p16(row,0,at);EngineImporter.p16(row,2,names.size());EngineImporter.p32(row,4,fee);row[8]=(byte)(g.optInt("tollType")==2?1:2);EngineImporter.p16(row,16,65535);EngineImporter.add(tg,row);EngineImporter.add(names,text);names.write(0);
   JSONObject lane=laneAt(lanes,g.optInt("pointIndex"));if(lane==null)continue;JSONArray units=lane.getJSONArray("units");ArrayList<Integer> hipass=new ArrayList<>();TreeSet<Integer> numbers=new TreeSet<>();boolean valid=true;
   for(int u=0;u<units.length();u++){JSONObject unit=units.getJSONObject(u);int number=unit.optInt("number",0);if(number<1||number>16||!numbers.add(number)){valid=false;break;}if((unit.optInt("type")&16)!=0&&unit.optInt("valid")!=0)hipass.add(number);}
   // Native HL2 stores up to eight explicit Hi-pass lane numbers, not a bit per lane.
   if(!valid||hipass.isEmpty()||hipass.size()>8)continue;Collections.sort(hipass);byte[] h=new byte[32];EngineImporter.p16(h,0,at);EngineImporter.p16(h,4,65535);EngineImporter.p32(h,8,laneNames.size());h[17]=(byte)(int)numbers.last();h[19]=(byte)hipass.size();for(int i=0;i<hipass.size();i++)h[20+i]=(byte)(int)hipass.get(i);EngineImporter.add(hl,h);EngineImporter.add(laneNames,text);laneNames.write(0);hlCount++;
  }
  byte[] n=names.toByteArray(),l=laneNames.toByteArray();ByteArrayOutputStream tb=new ByteArrayOutputStream();byte[] tsize=new byte[4];EngineImporter.p32(tsize,0,n.length);EngineImporter.add(tb,tsize);EngineImporter.add(tb,tg.toByteArray());EngineImporter.add(tb,n);out.blocks.put("TG4",EngineImporter.entry("TG4",chosen.size(),1,tb.toByteArray()));
  ByteArrayOutputStream hb=new ByteArrayOutputStream();byte[] hsize=new byte[8];EngineImporter.p32(hsize,0,l.length);EngineImporter.add(hb,hsize);EngineImporter.add(hb,hl.toByteArray());EngineImporter.add(hb,l);out.blocks.put("HL2",EngineImporter.entry("HL2",hlCount,1,hb.toByteArray()));RouteDiagnostics.event("tollgates_converted","tolls="+chosen.size()+" hipass_groups="+hlCount);
 }
 static JSONObject laneAt(JSONArray lanes,int vertex)throws Exception{if(lanes==null)return null;for(int i=0;i<lanes.length();i++){JSONObject l=lanes.getJSONObject(i);if(l.optInt("pointIndex",-1)!=vertex)continue;JSONArray units=l.optJSONArray("units");if(units==null)continue;for(int u=0;u<units.length();u++)if((units.getJSONObject(u).optInt("type")&16)!=0)return l;}return null;}
 private Tollgates(){}
}
