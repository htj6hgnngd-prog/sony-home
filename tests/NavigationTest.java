package local.sony.home;
public class NavigationTest {
 public static void main(String[] args) {
  check(Navigation.move(0,22)==1); check(Navigation.move(3,22)==3);
  check(Navigation.move(2,20)==6); check(Navigation.move(6,19)==2);
  check(Navigation.move(4,21)==4); check(Navigation.move(7,20)==7);
  check(Navigation.move(1,21)==0); System.out.println("7 navigation tests passed");
 }
 static void check(boolean b){if(!b)throw new AssertionError();}
}