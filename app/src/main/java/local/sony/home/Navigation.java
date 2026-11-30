package local.sony.home;
final class Navigation {
 static int move(int index,int key){
  int row=index/4,col=index%4;
  if(key==21)col=Math.max(0,col-1);
  if(key==22)col=Math.min(3,col+1);
  if(key==19)row=Math.max(0,row-1);
  if(key==20)row=Math.min(1,row+1);
  return row*4+col;
 }
}