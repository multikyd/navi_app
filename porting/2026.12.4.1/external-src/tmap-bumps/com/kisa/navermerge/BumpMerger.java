package com.kisa.navermerge;
import com.skt.tmap.engine.navigation.data.*;
import java.util.*;
/** Only the supplemental SDI slot is changed; native camera/section fields are preserved. */
public final class BumpMerger {
 static final Map<RGData,Plus> originals=new WeakHashMap<>();
 static boolean owned(RGData r){return (r.nSdiPlusID&0xff000000)==0x6e000000;}
 public static synchronized void restore(RGData r){Plus p=originals.remove(r);if(owned(r)){if(p!=null)p.set(r);else clear(r);}}
 static boolean camera(int t){return t>=0&&t<=8||t==75||t==76;}
 public static synchronized String merge(RGData r,RoadMatcher.Selection s){
  if(s==null)return "native";
  if(r.bSDIPlus&&r.nSdiPlusType!=22&&(r.bSdiPlusBlockSection||r.nSdiPlusBlockType>0||(camera(r.nSdiPlusType)&&r.nSdiPlusSpeedLimit>0)))return "native_protected";
  if(r.bSDIPlus&&r.nSdiPlusType==22&&r.nSdiPlusDist>0){
   boolean duplicate=valid(r.vpSdiPlusPointLat,r.vpSdiPlusPointLon)&&TileReader.distance(r.vpSdiPlusPointLat,r.vpSdiPlusPointLon,s.bump.lat,s.bump.lon)<15;
   if(duplicate||r.nSdiPlusDist<=s.distance)return "native";
  }
  SDIInfo nativeBump=null;if(r.sdiInfo!=null)for(SDIInfo n:r.sdiInfo)if(n!=null&&n.nSdiType==22&&n.nSdiDist>0&&(nativeBump==null||n.nSdiDist<nativeBump.nSdiDist))nativeBump=n;
  if(nativeBump!=null&&(nativeBump.nSdiDist<=s.distance||(valid(nativeBump.vpSdiPointLat,nativeBump.vpSdiPointLon)&&TileReader.distance(nativeBump.vpSdiPointLat,nativeBump.vpSdiPointLon,s.bump.lat,s.bump.lon)<15))){
   if(r.bSDIPlus&&r.nSdiPlusType==22&&r.nSdiPlusDist>0&&r.nSdiPlusDist<=nativeBump.nSdiDist)return "native";
   save(r);put(r,nativeBump.nSdiID,nativeBump.vpSdiPointLat,nativeBump.vpSdiPointLon,nativeBump.nSdiDist);return "native_nearest";
  }
  save(r);put(r,RoadMatcher.id(s.bump).hashCode(),s.bump.lat,s.bump.lon,(int)Math.round(s.distance));return "naver";
 }
 static boolean valid(double a,double b){return Double.isFinite(a)&&Double.isFinite(b)&&a>=33&&a<=39&&b>=124&&b<=132;}
 static void save(RGData r){originals.put(r,new Plus(r));}
 static void put(RGData r,int id,double lat,double lon,int distance){r.bSDIPlus=true;r.bSdiPlusTarget=true;r.bSdiPlusBlockSection=false;r.nSdiPlusType=22;r.nSdiPlusDist=Math.max(1,distance);r.nSdiPlusID=0x6e000000|(id&0x00ffffff);r.nSdiPlusObjectCnt=1;r.nSdiPlusPlayList=0;r.nSdiPlusSpeedLimit=0;r.nSdiPlusSection=0;r.nSdiPlusBlockType=0;r.nSdiPlusBlockDist=0;r.nSdiPlusBlockSpeed=0;r.nSdiPlusBlockTime=0;r.vpSdiPlusPointLat=lat;r.vpSdiPlusPointLon=lon;r.vpSdiPlusCurrentPosLat=r.vpPosPointLat;r.vpSdiPlusCurrentPosLon=r.vpPosPointLon;}
 static void clear(RGData r){r.bSDIPlus=false;r.bSdiPlusTarget=false;r.bSdiPlusBlockSection=false;r.nSdiPlusType=0;r.nSdiPlusDist=0;r.nSdiPlusID=0;r.nSdiPlusObjectCnt=0;r.nSdiPlusPlayList=0;r.nSdiPlusSpeedLimit=0;r.nSdiPlusSection=0;r.nSdiPlusBlockType=0;r.nSdiPlusBlockDist=0;r.nSdiPlusBlockSpeed=0;r.nSdiPlusBlockTime=0;r.vpSdiPlusPointLat=0;r.vpSdiPlusPointLon=0;r.vpSdiPlusCurrentPosLat=0;r.vpSdiPlusCurrentPosLon=0;}
 static final class Plus {
  final boolean a,b,c;final int[] n;final double[] p;
  Plus(RGData r){a=r.bSDIPlus;b=r.bSdiPlusTarget;c=r.bSdiPlusBlockSection;n=new int[]{r.nSdiPlusType,r.nSdiPlusDist,r.nSdiPlusID,r.nSdiPlusObjectCnt,r.nSdiPlusPlayList,r.nSdiPlusSpeedLimit,r.nSdiPlusSection,r.nSdiPlusBlockType,r.nSdiPlusBlockDist,r.nSdiPlusBlockSpeed,r.nSdiPlusBlockTime};p=new double[]{r.vpSdiPlusPointLat,r.vpSdiPlusPointLon,r.vpSdiPlusCurrentPosLat,r.vpSdiPlusCurrentPosLon};}
  void set(RGData r){r.bSDIPlus=a;r.bSdiPlusTarget=b;r.bSdiPlusBlockSection=c;r.nSdiPlusType=n[0];r.nSdiPlusDist=n[1];r.nSdiPlusID=n[2];r.nSdiPlusObjectCnt=n[3];r.nSdiPlusPlayList=n[4];r.nSdiPlusSpeedLimit=n[5];r.nSdiPlusSection=n[6];r.nSdiPlusBlockType=n[7];r.nSdiPlusBlockDist=n[8];r.nSdiPlusBlockSpeed=n[9];r.nSdiPlusBlockTime=n[10];r.vpSdiPlusPointLat=p[0];r.vpSdiPlusPointLon=p[1];r.vpSdiPlusCurrentPosLat=p[2];r.vpSdiPlusCurrentPosLon=p[3];}
 }
}
