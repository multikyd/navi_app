package com.kisa.navermerge;
import android.content.Context;
import android.os.SystemClock;
import android.util.Log;
import com.naver.map.hmac.Hmac;
import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.GZIPInputStream;

public final class SafetyRepository {
 static final String BASE="https://directions.map.naver.com/mmdata/";
 static final long DAY=86400000L;
 public static final class Snapshot {
  public final List<TileReader.Feature> roads,bumps;public final double lat,lon;public final long elapsed;
  Snapshot(List<TileReader.Feature> r,List<TileReader.Feature>b,double a,double o){roads=Collections.unmodifiableList(r);bumps=Collections.unmodifiableList(b);lat=a;lon=o;elapsed=SystemClock.elapsedRealtime();}
 }
 private static final ExecutorService executor=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"NaverSafetyTiles");t.setDaemon(true);return t;});
 private static volatile android.content.Context appContext;private static long networkChecked;private static String lastNetwork="";public static volatile String lastError="";
 private static volatile Snapshot snapshot;private static volatile File folder;private static boolean loading;private static long nextAttempt;
 public static volatile String status="not_initialized";
 public static synchronized void init(Context context){if(folder!=null)return;try{appContext=context.getApplicationContext();folder=new File(context.getApplicationContext().getFilesDir(),"naver_safety_cache");if(!folder.exists()&&!folder.mkdirs())throw new IOException("Cannot create tile cache");status="ready";}catch(Throwable e){status="cache_init_failed";Log.w("NaverBumpMerge",status,e);}}
 public static Snapshot current(){return snapshot;}
 public static synchronized void ensure(double lat,double lon){if(folder==null||loading||!Double.isFinite(lat)||!Double.isFinite(lon)||lat<33||lat>39||lon<124||lon>132)return;
  long now=SystemClock.elapsedRealtime();
  if(now-networkChecked>1000){networkChecked=now;try{android.net.ConnectivityManager cm=(android.net.ConnectivityManager)appContext.getSystemService(Context.CONNECTIVITY_SERVICE);android.net.Network net=cm.getActiveNetwork();String key=net==null?"none":net.toString();if(!key.equals(lastNetwork)){lastNetwork=key;nextAttempt=0;}}catch(Exception ignored){}}
  Snapshot s=snapshot;if(s!=null&&now-s.elapsed<6*3600000L&&TileReader.distance(lat,lon,s.lat,s.lon)<180)return;if(now<nextAttempt)return;
  loading=true;nextAttempt=now+5000;executor.execute(()->{try{load(lat,lon);status="loaded";lastError="";}catch(Throwable e){status="lookup_failed:"+e.getClass().getSimpleName();lastError=e.getClass().getSimpleName();synchronized(SafetyRepository.class){nextAttempt=SystemClock.elapsedRealtime()+60000;}Log.w("NaverBumpMerge",status+"; native guidance retained");}finally{synchronized(SafetyRepository.class){loading=false;}}});
 }
 private static void load(double lat,double lon)throws Exception{
  int[] versions=versions();int z=14;double da=600/111195.0,dl=da/Math.cos(Math.toRadians(lat));int left=TileReader.tileX(lon-dl,z),right=TileReader.tileX(lon+dl,z),top=TileReader.tileY(lat+da,z),bottom=TileReader.tileY(lat-da,z);
  if((right-left+1)*(bottom-top+1)>4)throw new IOException("Unexpected tile bounds");
  List<TileReader.Feature> roads=new ArrayList<>(),bumps=new ArrayList<>();Set<String> ids=new HashSet<>();
  for(int y=top;y<=bottom;y++)for(int x=left;x<=right;x++){
   for(TileReader.Feature f:TileReader.read(tile("link",versions[0],z,x,y),x,y,z))if(f.layer.equals("link")&&f.type==2)roads.add(f);
   for(TileReader.Feature f:TileReader.read(tile("safety",versions[1],z,x,y),x,y,z))if(f.layer.equals("safety")&&f.type==1&&RoadMatcher.number(f.properties,"t",-1)==104&&ids.add(RoadMatcher.id(f)))bumps.add(f);
  }
  if(roads.isEmpty())throw new IOException("No road geometry");snapshot=new Snapshot(roads,bumps,lat,lon);trimCache();Log.i("NaverBumpMerge","tiles_ready roads="+roads.size()+" bumps="+bumps.size()+" safety_version="+versions[1]);
 }
 private static int[] versions()throws Exception{
  File cache=new File(folder,"versions.json");JSONObject old=null;long age=System.currentTimeMillis()-cache.lastModified();
  if(cache.isFile()&&age>=0&&age<7*DAY)try{old=new JSONObject(new String(readFile(cache),StandardCharsets.UTF_8));}catch(Exception ignored){}
  if(old!=null&&age<6*3600000L)return new int[]{old.getInt("link"),old.getInt("safety")};
  try{JSONObject link=new JSONObject(new String(get("tiles/link"),StandardCharsets.UTF_8)),safety=new JSONObject(new String(get("tiles/safety"),StandardCharsets.UTF_8));
   int a=link.getInt("version"),b=safety.getInt("version");if(a<=0||b<=0||!link.getString("layer").equals("link")||!safety.getString("layer").equals("safety"))throw new IOException("Invalid version metadata");
   write(cache,new JSONObject().put("link",a).put("safety",b).toString().getBytes(StandardCharsets.UTF_8));return new int[]{a,b};
  }catch(Exception e){if(old!=null)return new int[]{old.getInt("link"),old.getInt("safety")};throw e;}
 }
 private static byte[] tile(String type,int version,int z,int x,int y)throws Exception{
  String name=type+"-"+version+"-"+z+"-"+x+"-"+y+".mvt";File file=new File(folder,name);long age=System.currentTimeMillis()-file.lastModified();
  if(file.isFile()&&age>=0&&age<7*DAY){byte[] bytes=readFile(file);file.setLastModified(System.currentTimeMillis());return bytes;}
  byte[] bytes=get("tiles/"+type+"/"+version+"/"+z+"/"+x+"/"+y+".mvt");
  // Validate before persisting: an HTML error page must never enter the cache.
  TileReader.read(bytes,x,y,z);write(file,bytes);return bytes;
 }
 private static byte[] readFile(File file)throws IOException{try(InputStream in=new FileInputStream(file)){return read(in);}}
 private static byte[] read(InputStream in)throws IOException{try(ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1){if(out.size()+n>8*1024*1024)throw new IOException("Tile response too large");out.write(buffer,0,n);}return out.toByteArray();}}
 private static void write(File file,byte[] bytes)throws IOException{File temp=new File(file.getParentFile(),file.getName()+".tmp");try(FileOutputStream out=new FileOutputStream(temp)){out.write(bytes);}Files.move(temp.toPath(),file.toPath(),StandardCopyOption.REPLACE_EXISTING);}
 private static byte[] get(String suffix)throws Exception{URL url=new URL(BASE+suffix);HttpURLConnection c=(HttpURLConnection)url.openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(8000);c.setReadTimeout(10000);c.setRequestProperty("Accept-Encoding","gzip");c.setRequestProperty("User-Agent","NaviSafetyProbe/0.1 Android");
  String ts=Long.toString(System.currentTimeMillis()),md=Hmac.digest(url.toString(),ts);if(md==null||md.isEmpty())throw new IOException("Native signer returned no digest");c.setRequestProperty("x-consumer-id","mapmobileapps.mapmobileapps");c.setRequestProperty("x-hmac-msgpad",ts);c.setRequestProperty("x-hmac-md",md);
  try{int code=c.getResponseCode();if(code!=200)throw new IOException("Safety HTTP "+code);InputStream raw=c.getInputStream();try(InputStream in="gzip".equalsIgnoreCase(c.getContentEncoding())?new GZIPInputStream(raw):raw){return read(in);}}finally{c.disconnect();}}
 private static void trimCache(){File[] fs=folder.listFiles((d,n)->n.endsWith(".mvt"));if(fs==null)return;Arrays.sort(fs,Comparator.comparingLong(File::lastModified));long size=0;for(File f:fs)size+=f.length();for(int i=0;i<fs.length;i++){if(fs.length-i<=64&&size<=32*1024*1024L)break;long length=fs[i].length();if(fs[i].delete())size-=length;}}
}
