package local.sony.home;
import java.util.*;
public class FlowerGlassTest {
 static void check(boolean b){if(!b)throw new AssertionError();}
 static boolean near(double a,double b){return Math.abs(a-b)<0.00001;}
 static ContinueRow.Item item(String id,long time,long pos,long dur){
  return new ContinueRow.Item("com.google.android.youtube.tv",id,"Title "+id,null,time,pos,dur);
 }
 public static void main(String[] args){
  // Night movement must be apparent within two seconds, with a seamless turn.
  check(Math.abs(MotionSpec.ridgeOffset(2000,true)-MotionSpec.ridgeOffset(0,true))>=14);
  check(Math.abs(MotionSpec.ridgeOffset(2000,false)-MotionSpec.ridgeOffset(0,false))>=20);
  check(near(MotionSpec.ridgeOffset(100000,true),MotionSpec.ridgeOffset(0,true)));
  check(near(MotionSpec.ridgeOffset(50000,false),MotionSpec.ridgeOffset(0,false)));
  for(boolean night:new boolean[]{false,true})for(long t=0;t<=100000;t+=1373){
   double off=MotionSpec.ridgeOffset(t,night),prev=-1;
   for(int x=0;x<=1920;x+=5){
    double p=MotionSpec.refractionX(x,off);
    check(p>=0&&p<=1920&&p>prev);prev=p;
   }
   check(near(MotionSpec.refractionX(0,off),0)&&near(MotionSpec.refractionX(1920,off),1920));
  }
  check(Math.abs(MotionSpec.refractionX(900,MotionSpec.ridgeOffset(0,true))-MotionSpec.refractionX(900,MotionSpec.ridgeOffset(2000,true)))>1);
  check(near(MotionSpec.glassPhase(0),MotionSpec.glassPhase(50000)));
  check(near(MotionSpec.glassPhase(12500),1));
  check(near(MotionSpec.glassPhase(37500),-1));
  check(near(MotionSpec.focusScale(0),1));
  check(near(MotionSpec.focusScale(200),1.02));
  check(MotionSpec.focusScale(100)>1&&MotionSpec.focusScale(100)<1.02);
  check(ContinueRow.visible(Collections.emptyList(),0).isEmpty());
  List<ContinueRow.Item> one=ContinueRow.sorted(Arrays.asList(item("a",1,2,10)));
  check(ContinueRow.visible(one,0).size()==1);
  List<ContinueRow.Item> many=ContinueRow.sorted(Arrays.asList(item("a",1,2,10),item("b",4,3,10),item("c",2,4,10),item("a",5,6,10),item("d",3,1,10)));
  check(many.size()==4&&many.get(0).uri.equals("a")&&many.get(1).uri.equals("b"));
  check(ContinueRow.visible(many,0).size()==3&&ContinueRow.visible(many,1).get(2).uri.equals("c"));
  check(near(many.get(0).progress(),.6));
  check(item("e",1,-1,10).progress()==-1);
  check(item("e",1,5,0).progress()==-1);
  check(item("e",1,15,10).progress()==1);
  System.out.println("Flower Glass: motion and real-history window tests passed");
 }
}