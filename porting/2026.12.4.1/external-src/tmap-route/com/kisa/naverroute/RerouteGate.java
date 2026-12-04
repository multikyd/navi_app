package com.kisa.naverroute;
/** A single active query and bounded retry backoff; independent of Android clocks. */
final class RerouteGate {private boolean running;private long notBefore;private int failures;
 synchronized boolean blocked(long now){return running||now<notBefore;}synchronized boolean running(){return running;}
 synchronized boolean begin(long now){if(blocked(now))return false;running=true;return true;}
 synchronized void succeeded(long now){running=false;failures=0;notBefore=now+3000;}
 synchronized void failed(long now){running=false;failures=Math.min(failures+1,4);notBefore=now+Math.min(30000,5000L<<(failures-1));}
 synchronized void reset(){running=false;notBefore=0;failures=0;}}
