package com.kisa.naver;

/** Geometry and explicit enum translations shared by the Android bridge and host checks. */
public final class BridgeMath {
  /** -10 is the persisted 10 percent option; other values retain native integer-speed behavior. */
  public static boolean warningExceeded(double speed, double limit, int buffer) {
    if (Double.isNaN(speed) || Double.isInfinite(speed) || Double.isNaN(limit) || Double.isInfinite(limit) || limit <= 0) return false;
    return buffer == -10 ? speed * 10.0 > limit * 11.0 : (int)speed > (int)limit + buffer;
  }

  public static double distance(double a, double b, double c, double d) {
    double x=Math.toRadians(c-a), y=Math.toRadians(d-b);
    double h=Math.sin(x/2)*Math.sin(x/2)+Math.cos(Math.toRadians(a))*Math.cos(Math.toRadians(c))*Math.sin(y/2)*Math.sin(y/2);
    return 12742000*Math.asin(Math.sqrt(Math.max(0,Math.min(1,h))));
  }
  public static double[] relative(double lat,double lon,double heading,double targetLat,double targetLon) {
    double north=Math.toRadians(targetLat-lat)*6371000;
    double east=Math.toRadians(targetLon-lon)*6371000*Math.cos(Math.toRadians(lat));
    double h=Math.toRadians(heading);
    return new double[]{north*Math.cos(h)+east*Math.sin(h),east*Math.cos(h)-north*Math.sin(h)};
  }
  public static boolean ahead(double lat,double lon,double heading,double a,double b) {
    double[] r=relative(lat,lon,heading,a,b);
    return r[0]>2 && Math.abs(r[1])<Math.max(15,Math.min(35,r[0]*0.2));
  }
  public static int turn(String name) {
    if(name.equals("Straight") || name.equals("LaneChangeStraight")) return 11;
    if(name.equals("Left")) return 12;
    if(name.equals("Right")) return 13;
    if(name.equals("UTurn") || name.equals("Uturn")) return 14;
    if(name.equals("LeftDirection") || name.equals("Direction11")) return 16;
    if(name.equals("Direction8")) return 17;
    if(name.equals("RightDirection") || name.equals("Direction1")) return 18;
    if(name.equals("Direction4")) return 19;
    return -1;
  }
  public static int safety(String code) {
    if(code.equals("SpeedBump")) return 22;
    if(code.equals("SpeedCam") || code.equals("BoxSpeedCam") || code.equals("VariableSpeedCam")) return 1;
    if(code.equals("SpeedSignalCam") || code.equals("VariableSpeedSignalCam")) return 0;
    if(code.equals("MoveSpeedCam")) return 7;
    if(code.equals("StartSectionSpeedCam") || code.equals("VariableSectionStart")) return 2;
    if(code.equals("EndSectionSpeedCam") || code.equals("VariableSectionEnd")) return 3;
    if(code.equals("SchoolZone")) return 20;
    if(code.equals("TooAccidentArea") || code.equals("DeathZone")) return 29;
    if(code.equals("DangerousCurve") || code.equals("LeftCurve") || code.equals("RightCurve")) return 30;
    return -1;
  }
  public static int remaining(long expiry,long now) {return (int)Math.max(0,Math.min(300,(expiry-now+999)/1000));}
  public static String direction(int turn,double distance) {
    if(distance>50) return "straight";
    switch(turn){case 12:case 16:case 17:return "left";case 13:case 18:case 19:return "right";case 14:return "uturn";case 11:return "straight";default:return "";}
  }
}
