package local.sony.home;
final class Navigation {
 static int move(int index,int key,int[] rows,int page){
  int count=0; for(int n:rows)count+=n;
  if(index<4){
   if(key==19)return Math.max(0,index-1);
   if(key==20)return Math.min(3,index+1);
   if(key==22&&count>0)return 4;
   return index;
  }
  if(count==0||index>=4+count)return Math.min(3,page);
  int row=0,start=4;
  while(row<rows.length&&index>=start+rows[row]){start+=rows[row];row++;}
  if(row==rows.length)return page;
  int col=index-start;
  if(key==21)return col==0?page:index-1;
  if(key==22)return col==rows[row]-1?index:index+1;
  if(key==19||key==20){
   int r=row+(key==19?-1:1);
   while(r>=0&&r<rows.length&&rows[r]==0)r+=(key==19?-1:1);
   if(r<0||r>=rows.length)return index;
   int offset=4;for(int i=0;i<r;i++)offset+=rows[i];
   // Proportional centers when moving between rows of different widths.
   return offset+Math.min(rows[r]-1,(int)((col+.5)*rows[r]/rows[row]));
  }
  return index;
 }
}