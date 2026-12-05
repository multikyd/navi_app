package com.kisa.transport;
import android.graphics.Rect;import android.view.*;import android.widget.*;import java.util.*;
/** Places additional UI in free map space; hides it if every candidate covers native guidance. */
public final class GuidancePlacement {
 static final int TMAP_SPEED_GAP_DP=6;
 static final int SWITCH_MIN_TOP_DP=180;
 static final double SWITCH_TOP_FRACTION=.38;
 private static final Map<View,Float> speedTranslations=new WeakHashMap<>();
 private static final Map<View,ProgressLayout> progressLayouts=new WeakHashMap<>();
 private static final class ProgressLayout {
  final Rect padding;
  final int height;
  final Map<ViewGroup,Boolean> clipping=new WeakHashMap<>();
  ProgressLayout(View progress){
   padding=new Rect(progress.getPaddingLeft(),progress.getPaddingTop(),progress.getPaddingRight(),progress.getPaddingBottom());
   height=progress.getLayoutParams().height;
  }
  void allowOverflow(ViewGroup parent){
   clipping.putIfAbsent(parent,parent.getClipChildren());
   if(parent.getClipChildren())parent.setClipChildren(false);
  }
  void restoreClipping(){
   for(Map.Entry<ViewGroup,Boolean> entry:clipping.entrySet())entry.getKey().setClipChildren(entry.getValue());
   clipping.clear();
  }
 }
 static int dp(View v,int n){return (int)(v.getResources().getDisplayMetrics().density*n+.5f);}
 public static int id(View root,String name){for(String pkg:new String[]{root.getContext().getPackageName(),"com.naver.map","com.skt.tmap.ku"}){int found=root.getResources().getIdentifier(name,"id",pkg);if(found!=0)return found;}return 0;}
 public static Rect nativeSignal(View root){int[] origin=new int[2];root.getLocationOnScreen(origin);for(String name:new String[]{"signal_container","traffic_signal_view","v_traffic_light","v_traffic_signal","v_signal_info"}){int id=id(root,name);View v=id==0?null:root.findViewById(id);if(v!=null&&v.isShown()&&v.getWidth()>0&&v.getHeight()>0&&v.getHeight()<root.getHeight()/3){int[] at=new int[2];v.getLocationOnScreen(at);return new Rect(at[0]-origin[0],at[1]-origin[1],at[0]-origin[0]+v.getWidth(),at[1]-origin[1]+v.getHeight());}}return ComposeRegions.signal(root);}
 static boolean free(Rect candidate,List<Rect> occupied,int width,int height,int gap){if(candidate.left<gap||candidate.right>width-gap||candidate.top<gap||candidate.bottom>height-gap)return false;for(Rect r:occupied)if(Rect.intersects(candidate,r))return false;return true;}
 static Integer naverSearchCenter(View root){
  Rect best=null;
  for(ComposeRegions.Region region:ComposeRegions.get(root)){
   Rect bounds=region.bounds;
   if(bounds.width()>dp(root,88)||bounds.height()>dp(root,88)
       ||bounds.centerX()<root.getWidth()*.75
       ||!region.description.contains("ContentDescription 검색 "))continue;
   if(best==null||bounds.top<best.top)best=bounds;
  }
  return best==null?null:best.centerX();
 }
 static void position(View extra,int x,int y){FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)extra.getLayoutParams();if(p.gravity!=(Gravity.TOP|Gravity.LEFT)||p.leftMargin!=x||p.topMargin!=y){p.gravity=Gravity.TOP|Gravity.LEFT;p.leftMargin=x;p.topMargin=y;extra.setLayoutParams(p);}}
 static boolean isTmap(View root){return root.getContext().getPackageName().equals("com.skt.tmap.ku");}
 static Rect bounds(View root,View child){
  int[] origin=new int[2],at=new int[2];
  root.getLocationOnScreen(origin);child.getLocationOnScreen(at);
  int x=at[0]-origin[0],y=at[1]-origin[1];
  return new Rect(x,y,x+child.getWidth(),y+child.getHeight());
 }
 static View tmapSpeedCard(View root){
  View sign=root.findViewById(id(root,"LimitSpeedSign"));
  View speed=root.findViewById(id(root,"speedNumberArea"));
  return sign!=null&&speed!=null&&sign.getParent()==speed.getParent()
      &&speed.getParent() instanceof View?(View)speed.getParent():null;
 }
 static void resetTmapSpeed(View root){
  if(root==null||!isTmap(root))return;
  View card=tmapSpeedCard(root);
  Float original=speedTranslations.remove(card);
  if(original!=null)card.setTranslationY(original);
 }
 static boolean placeTmapSignal(FrameLayout root,View panel,int width,int height){
  if(!isTmap(root))return false;
  Rect signal=nativeSignal(root);
  View card=tmapSpeedCard(root);
  if(signal==null){
   resetTmapSpeed(root);
   return false;
  }
  int gap=dp(root,TMAP_SPEED_GAP_DP),top=signal.bottom+gap;
  int x=Math.max(0,Math.min(signal.left,root.getWidth()-width));
  if(top+height>root.getHeight()){
   resetTmapSpeed(root);
   return false;
  }
  if(card==null)return false;
  if(!card.isShown()||card.getHeight()==0){
   resetTmapSpeed(root);
   position(panel,x,top);
   return true;
  }
  Rect speed=bounds(root,card);
  float original=speedTranslations.getOrDefault(card,card.getTranslationY());
  speed.offset(0,Math.round(original-card.getTranslationY()));
  int shift=Math.max(0,top+height+gap-speed.top);
  if(speed.bottom+shift>root.getHeight()){
   resetTmapSpeed(root);
   return false;
  }
  if(shift==0)resetTmapSpeed(root);
  else{
   speedTranslations.put(card,original);
   card.setTranslationY(original+shift);
  }
  position(panel,x,top);
  return true;
 }
 static void resetTmapProgress(View root){
  if(root==null||!isTmap(root))return;
  View progress=root.findViewById(id(root,"progress_main"));
  ProgressLayout original=progressLayouts.remove(progress);
  if(original==null)return;
  Rect padding=original.padding;
  progress.setPadding(padding.left,padding.top,padding.right,padding.bottom);
  setProgressHeight(progress,original.height);
  original.restoreClipping();
 }
 static void setProgressHeight(View progress,int height){
  ViewGroup.LayoutParams params=progress.getLayoutParams();
  if(params.height!=height){
   params.height=height;
   progress.setLayoutParams(params);
  }
 }
 static int tmapProgressEnd(FrameLayout root,View track,int trackTop,int nativeEnd){
  Rect trackBounds=bounds(root,track);
  View marker=root.findViewById(id(root,"driving_icon"));
  int markerHalfWidth=marker==null?dp(root,15):Math.max(dp(root,15),(marker.getWidth()+1)/2);
  int markerHalfHeight=marker==null?dp(root,15):Math.max(dp(root,15),(marker.getHeight()+1)/2);
  int left=Math.min(trackBounds.left,trackBounds.centerX()-markerHalfWidth);
  int right=Math.max(trackBounds.right,trackBounds.centerX()+markerHalfWidth);
  int buttonTop=Integer.MAX_VALUE;
  for(String name:new String[]{"btn_car_home","btn_driving_where_to_go","search_button"}){
   View button=root.findViewById(id(root,name));
   if(button==null||!button.isShown()||button.getWidth()==0||button.getHeight()==0)continue;
   Rect area=bounds(root,button);
   if(area.left<right&&area.right>left&&area.bottom>trackTop)buttonTop=Math.min(buttonTop,area.top);
  }
  if(buttonTop==Integer.MAX_VALUE)return nativeEnd;
  int end=Math.min(root.getHeight(),buttonTop)-markerHalfHeight-dp(root,6);
  return end>trackTop?end:nativeEnd;
 }
 static void resizeTmapProgress(FrameLayout root,View progress,ViewGroup host,View track,
                                Rect hostBounds,int trackTop,ProgressLayout original){
  Rect padding=original.padding;
  int end=tmapProgressEnd(root,track,trackTop,hostBounds.bottom-padding.bottom);
  int height=Math.max(hostBounds.height(),end-hostBounds.top);
  int paddingTop=trackTop-hostBounds.top;
  int paddingBottom=hostBounds.top+height-end;
  if(height>hostBounds.height()){
   original.allowOverflow(host);
   if(host.getParent() instanceof ViewGroup &&
      host.getParent().getClass().getName().startsWith("androidx.compose.ui.viewinterop.")){
    original.allowOverflow((ViewGroup)host.getParent());
   }
  }else original.restoreClipping();
  if(progress.getPaddingTop()!=paddingTop||progress.getPaddingBottom()!=paddingBottom)
   progress.setPadding(padding.left,paddingTop,padding.right,paddingBottom);
  setProgressHeight(progress,height>hostBounds.height()?height:original.height);
 }
 static boolean aboveTmapProgress(FrameLayout root,View extra,List<Rect> occupied,int[] origin,int gap,int width,int height){
  if(!isTmap(root))return false;
  View track=root.findViewById(id(root,"progress_container"));
  View progress=root.findViewById(id(root,"progress_main"));
  if(progress==null||!(progress.getParent() instanceof FrameLayout)||track==null||
      !track.isShown()||track.getWidth()==0||track.getHeight()==0){
   resetTmapProgress(root);
   return false;
  }
  int[] at=new int[2];track.getLocationOnScreen(at);
  int center=at[0]-origin[0]+track.getWidth()/2;
  if(center<root.getWidth()/2)return false;
  int x=Math.min(root.getWidth()-width,center-width/2);
  ViewGroup host=(ViewGroup)progress.getParent();
  Rect hostBounds=bounds(root,host);
  int top=Math.max(dp(root,SWITCH_MIN_TOP_DP),(int)(root.getHeight()*SWITCH_TOP_FRACTION));
  int last=hostBounds.bottom-dp(root,80)-height-gap;
  for(int y=top;y<=last;y+=dp(root,8)){
   Rect candidate=new Rect(x,y,x+width,y+height);
   if(free(candidate,occupied,root.getWidth(),root.getHeight(),0)){
    ProgressLayout original=progressLayouts.computeIfAbsent(progress,ProgressLayout::new);
    int trackTop=Math.max(hostBounds.top+original.padding.top,y+height+gap);
    resizeTmapProgress(root,progress,host,track,hostBounds,trackTop,original);
    position(extra,x,y);
    return true;
   }
  }
  resetTmapProgress(root);
  return false;
 }
 static void obstacles(View v,View extra,List<Rect> out,int[] origin){if(v==extra||!v.isShown())return;String id="";try{id=v.getResources().getResourceEntryName(v.getId()).toLowerCase(Locale.ROOT);}catch(Exception ignored){}
  if("progress_main".equals(id)&&isTmap(v)&&"kisa-guidance-switch".equals(extra.getTag()))return;
  boolean protectedName=id.matches(".*(speed|traffic|signal|lane|tbt|first_bg|second|guide_distance|turn|crossroad|safety|camera|limit_sign).*"),added=v.getTag()!=null&&String.valueOf(v.getTag()).matches(".*(signal|guidance-switch|naver-place).*"),leaf=!(v instanceof ViewGroup);
  boolean largeGroup=!leaf&&v.getWidth()>extra.getRootView().getWidth()*.75&&v.getHeight()>extra.getRootView().getHeight()*.25;
  if((protectedName||added||v.isClickable())&&!largeGroup&&v.getWidth()>0&&v.getHeight()>0&&v.getWidth()*v.getHeight()<extra.getRootView().getWidth()*extra.getRootView().getHeight()*.65){int[] at=new int[2];v.getLocationOnScreen(at);Rect r=new Rect(at[0]-origin[0],at[1]-origin[1],at[0]-origin[0]+v.getWidth(),at[1]-origin[1]+v.getHeight());r.inset(-dp(v,6),-dp(v,6));out.add(r);if(protectedName)return;}
  if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++)obstacles(((ViewGroup)v).getChildAt(i),extra,out,origin);
 }
 public static void place(FrameLayout root,View extra,boolean left){if(root.getWidth()==0||root.getHeight()==0)return;int[] origin=new int[2];root.getLocationOnScreen(origin);List<Rect> occupied=new ArrayList<>();obstacles(root,extra,occupied,origin);int gap=dp(root,12),w=extra.getMeasuredWidth(),h=extra.getMeasuredHeight();if(w<=0||h<=0)return;int first=Math.max(dp(root,SWITCH_MIN_TOP_DP),(int)(root.getHeight()*SWITCH_TOP_FRACTION));
  for(ComposeRegions.Region region:ComposeRegions.get(root)){Rect r=region.bounds;if(!(region.clickable||region.description.contains("Text")||region.description.contains("속도")||region.description.contains("km/h")||region.description.contains("안전운전")||region.description.contains("카메라")||region.description.contains("단속")||region.description.contains("표지판"))||r.width()<=0||r.height()<=0||r.width()*r.height()>root.getWidth()*root.getHeight()*.4)continue;Rect padded=new Rect(r);padded.inset(-dp(root,6),-dp(root,6));occupied.add(padded);}
  boolean assistancePanel="kisa-direction-signal".equals(extra.getTag())||"kisa-naver-signal".equals(extra.getTag());
  if("kisa-direction-signal".equals(extra.getTag())&&placeTmapSignal(root,extra,w,h))return;
  if(String.valueOf(extra.getTag()).contains("signal")){Rect anchor=nativeSignal(root);if(anchor!=null){
   if(assistancePanel){
    int x=Math.max(0,anchor.left);
    for(int top=anchor.bottom+gap;top<=anchor.bottom+gap*3;top+=gap){
     Rect below=new Rect(x,top,x+w,top+h);
     if(free(below,occupied,root.getWidth(),root.getHeight(),0)){position(extra,x,top);return;}
    }
    extra.setVisibility(View.GONE);
    return;
   }
   for(int x:new int[]{root.getWidth()-w-gap,anchor.right+gap}){if(x<anchor.right+gap)continue;Rect candidate=new Rect(x,anchor.top,x+w,anchor.top+h);if(free(candidate,occupied,root.getWidth(),root.getHeight(),gap)){position(extra,candidate.left,candidate.top);return;}}}}
  if(String.valueOf(extra.getTag()).contains("signal")){first=dp(root,180);for(int id:new int[]{id(root,"v_second"),id(root,"v_first_bg"),0x7f0a0fb0,0x7f0a06ce}){View anchor=id==0?null:root.findViewById(id);if(anchor!=null&&anchor.isShown()&&anchor.getHeight()>0&&anchor.getHeight()<root.getHeight()/2){int[] pos=new int[2];anchor.getLocationOnScreen(pos);first=pos[1]+anchor.getHeight()-origin[1]+gap;break;}}}
  boolean guidanceSwitch="kisa-guidance-switch".equals(extra.getTag());
  if(guidanceSwitch&&aboveTmapProgress(root,extra,occupied,origin,gap,w,h))return;
  if(guidanceSwitch&&isTmap(root)){
   View progress=root.findViewById(id(root,"progress_main"));
   if(progress!=null&&progress.isShown())occupied.add(bounds(root,progress));
  }
  int sides=guidanceSwitch||assistancePanel?1:2;
  for(int side=0;side<sides;side++){
   boolean atLeft=assistancePanel||!guidanceSwitch&&(side==0?left:!left);
   int x=atLeft?gap:root.getWidth()-w-gap;
   if(guidanceSwitch){
    int searchId=id(root,"search_button");View search=searchId==0?null:root.findViewById(searchId);
    Integer center=null;
    if(search!=null&&search.isShown()){
     int[] at=new int[2];search.getLocationOnScreen(at);
     center=at[0]-origin[0]+search.getWidth()/2;
    }else if(root.getContext().getPackageName().equals("com.nhn.android.nmap")){
     center=naverSearchCenter(root);
    }
    if(center!=null&&center>=root.getWidth()/2)x=Math.min(root.getWidth()-w,center-w/2);
   }
   for(int y=first;y+h<root.getHeight()-dp(root,130);y+=dp(root,24)){
    Rect candidate=new Rect(x,y,x+w,y+h);
    if(free(candidate,occupied,root.getWidth(),root.getHeight(),0)){position(extra,x,y);return;}
   }
  }
  extra.setVisibility(View.GONE);
 }
 private GuidancePlacement(){}
}
