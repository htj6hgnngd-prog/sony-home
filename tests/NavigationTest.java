package local.sony.home;
public class NavigationTest {
 static void eq(int got,int want){if(got!=want)throw new AssertionError(got+" != "+want);}
 public static void main(String[] a){
  int[] home={4,3,2};
  eq(Navigation.move(4,21,home,0),0);
  eq(Navigation.move(0,22,home,0),4);
  eq(Navigation.move(7,22,home,0),7);
  eq(Navigation.move(7,20,home,0),10);
  eq(Navigation.move(10,20,home,0),12);
  eq(Navigation.move(12,19,home,0),10);
  eq(Navigation.move(1,20,home,0),2);
  eq(Navigation.move(3,20,home,0),3);
  eq(Navigation.move(4,21,new int[]{4,1},1),1);
  eq(Navigation.move(7,20,new int[]{4,1},1),8);
  eq(Navigation.move(1,22,new int[]{},1),1);
  eq(Navigation.move(4,20,new int[]{4,0,2},0),8);
  eq(Navigation.move(8,19,new int[]{4,0,2},0),4);
  eq(Navigation.move(0,19,home,0),0);
  System.out.println("14 navigation tests passed");
 }
}