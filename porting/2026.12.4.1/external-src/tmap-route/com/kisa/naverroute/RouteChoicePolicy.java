package com.kisa.naverroute;
/** Compare actual travel seconds. An unavailable route never wins. */
public final class RouteChoicePolicy {
 public static boolean naver(long tmapSeconds,long naverSeconds){return naverSeconds>0&&(tmapSeconds<=0||naverSeconds<=tmapSeconds);}
 private RouteChoicePolicy(){}
}
