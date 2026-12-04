package com.kisa.naverroute;
import java.io.*;import java.util.*;import org.json.*;
/** Selected-route lane arrows and recommendations in the native TL5 layout. */
final class RouteLanes {
 static final int[] ANGLES={0,45,90,135,180,225,270,315};
 static int color(int value){switch(value){case 1:return 1;case 2:return 2;case 4:return 5;case 8:return 4;case 16:return 3;default:return 0;}}
 static int angle(int bits){for(int i=0;i<8;i++)if((bits&(1<<i))!=0)return ANGLES[i];return 360;}
 static void apply(EngineImporter.Container out,JSONObject route,EngineImporter.Shape shape,ArrayList<Double> positions)throws Exception{
  JSONArray lanes=route.optJSONArray("lanes");TreeMap<Integer,byte[]> records=new TreeMap<>();ByteArrayOutputStream extra=new ByteArrayOutputStream();
  if(lanes!=null)for(int i=0;i<lanes.length();i++){
   JSONObject lane=lanes.getJSONObject(i);JSONArray units=lane.optJSONArray("units");int index=lane.optInt("pointIndex",-1);if(units==null||units.length()==0||units.length()>12)continue;
   EngineImporter.require(index>=0&&index<shape.originalToPoint.length,"Lane vertex bounds");int vertex=EngineImporter.nearest(positions,shape.points.get(shape.originalToPoint[index]).s);
   TreeMap<Integer,JSONObject> ordered=new TreeMap<>();boolean supported=true;for(int u=0;u<units.length();u++){JSONObject unit=units.getJSONObject(u);int n=unit.optInt("number",0);if(n<1||n>units.length()||ordered.put(n,unit)!=null||(unit.optInt("guide")&~255)!=0)supported=false;}if(!supported||ordered.size()!=units.length())continue;
   byte[] row=new byte[32];EngineImporter.p16(row,0,vertex);row[2]=(byte)units.length();int available=0,colored=0,lineColor=0,directions=0,common=255;TreeMap<Integer,Integer> masks=new TreeMap<>();
   for(Map.Entry<Integer,JSONObject> entry:ordered.entrySet()){int bit=1<<(entry.getKey()-1);JSONObject unit=entry.getValue();int guide=unit.optInt("guide"),valid=unit.optInt("valid");if(guide==0||(valid&~guide)!=0){supported=false;break;}
    for(int d=0;d<8;d++)if((guide&(1<<d))!=0)masks.put(ANGLES[d],masks.getOrDefault(ANGLES[d],0)|bit);
    if(valid!=0){available|=bit;directions|=valid;common&=valid;int c=color(unit.optInt("color"));if(c!=0){if(lineColor!=0&&lineColor!=c){supported=false;break;}lineColor=c;colored|=bit;}}
   }
   if(!supported||available==0)continue;row[5]=(byte)masks.size();EngineImporter.p16(row,16,available);EngineImporter.p16(row,18,angle(common!=0?common:directions));EngineImporter.p32(row,20,extra.size());row[29]=(byte)lineColor;
   // TL5's coloured-lane mask is eight bits; retain every lane's
   // availability in its 12-bit mask and omit colour when it cannot represent it.
   if((colored&~255)==0)row[30]=(byte)colored;else row[29]=0;
   for(Map.Entry<Integer,Integer> item:masks.entrySet()){byte[] direction=new byte[4];EngineImporter.p16(direction,0,item.getValue());EngineImporter.p16(direction,2,item.getKey());EngineImporter.add(extra,direction);}records.put(vertex,row);
  }
  ByteArrayOutputStream body=new ByteArrayOutputStream();byte[] header=new byte[12];EngineImporter.p32(header,0,extra.size());EngineImporter.add(body,header);for(byte[] row:records.values())EngineImporter.add(body,row);EngineImporter.add(body,extra.toByteArray());out.blocks.put("TL5",EngineImporter.entry("TL5",records.size(),1,body.toByteArray()));RouteDiagnostics.event("route_lanes","rows="+records.size()+" extension_bytes="+extra.size());
 }
 private RouteLanes(){}
}
