package com.skt.tmap.engine.navigation.data;
public class AheadLinkData {
 public int mesh,link,direction,distance,length; public double lat,lon;
 public int getMeshId(){return mesh;} public int getLinkId(){return link;}
 public int getLinkDirection(){return direction;} public int getDistanceFromCurrent(){return distance;}
 public int getLinkDistance(){return length;} public double getLinkEndLat(){return lat;} public double getLinkEndLon(){return lon;}
}