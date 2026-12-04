package com.kisa.naver;
/** Monotonic, GPS-independent health policy. No driving data is created. */
public final class RecordingPolicy {
 public String expected="",message="";public long lastSeen;
 public void arm(String token,long now){if(token!=null&&token.matches("[0-9a-fA-F-]{36}")&&!token.equals(expected)){expected=token;lastSeen=now;message="";}}
 public void clear(){expected="";message="";lastSeen=0;}
 public void health(String token,String status,String mode,boolean route,long mainAge,long guidanceAge,long startedAge,long now){
  if(status.equals("active")&&!token.equals(expected))arm(token,now);
  if(expected.isEmpty())return;
  if(!token.equals(expected)){missing(now);return;}
  lastSeen=now;
  if(status.equals("stopped")){clear();return;}
  if(status.equals("interrupted")){message="티맵 기록 중단 · 앱 상태를 확인해 주세요";return;}
  if(mainAge>10000){message="티맵 응답 지연 · 주행 기록 확인 필요";return;}
  if(status.equals("active")&&(startedAge<0||startedAge>=15000)&&(!mode.equals("REAL_DRIVE")||!route||guidanceAge<0||guidanceAge>15000)){message="티맵 주행 정보 갱신 중단 · 기록 확인 필요";return;}
  message="";
 }
 public void missing(long now){if(!expected.isEmpty()&&now-lastSeen>=10000)message="티맵 연결 끊김 · 주행 기록 확인 필요";}
}
