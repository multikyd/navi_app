package com.kisa.naverroute;
import java.io.*;import java.util.*;
/** WP2 v3 stores vertex and distance/time of each successive waypoint leg. */
final class RouteWaypoints {
 static void apply(EngineImporter.Container out,ArrayList<int[]> guides,int[] distance,int[] time)throws Exception{
  ByteArrayOutputStream rows=new ByteArrayOutputStream();int count=0,previous=0;
  for(int[] guide:guides)if(guide[1]>=185&&guide[1]<=189){EngineImporter.require(guide[1]==185+count&&count<5,"Waypoint order mismatch");int at=guide[0];EngineImporter.require(at>previous&&at<distance.length-1,"Waypoint vertex order");byte[] row=new byte[16];EngineImporter.p16(row,0,at);EngineImporter.p32(row,2,distance[at]-distance[previous]);EngineImporter.p32(row,6,time[at]-time[previous]);EngineImporter.add(rows,row);previous=at;count++;}
  out.blocks.put("WP2",EngineImporter.entry("WP2",count,3,rows.toByteArray()));if(count>0)RouteDiagnostics.event("route_waypoints","count="+count);
 }
 private RouteWaypoints(){}
}
