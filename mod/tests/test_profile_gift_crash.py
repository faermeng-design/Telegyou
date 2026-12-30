from pathlib import Path
import unittest
from test_login_snow_410 import run_java
ROOT=Path(__file__).resolve().parents[2]

class GiftsCrash(unittest.TestCase):
    def test_null_gift_rows_and_duplicate_documents(self):
        source=(ROOT/'TMessagesProj/src/main/java/org/telegram/ui/Gifts/ProfileGiftsContainer.java').read_text()
        method=source[source.index('    public long getLastEmojisHash()'):source.index('    private int visibleHeight',source.index('    public long getLastEmojisHash()'))]
        run_java("""
import java.util.*;
class Test {
 static class TLRPC { static class Document { long id; Document(long i){id=i;} } }
 static class TL_stars {
  static class StarGift { TLRPC.Document d; StarGift(long id){d=id==0?null:new TLRPC.Document(id);} TLRPC.Document getDocument(){return d;} }
  static class SavedStarGift { StarGift gift; SavedStarGift(StarGift g){gift=g;} }
 }
 static class ListData { ArrayList<TL_stars.SavedStarGift> gifts=new ArrayList<>(); }
 ListData list=new ListData();
""" + method + """
 public static void main(String[] args) {
  Test t=new Test();
  assert t.getLastEmojisHash()==0;
  t.list.gifts.add(null);
  t.list.gifts.add(new TL_stars.SavedStarGift(null));
  t.list.gifts.add(new TL_stars.SavedStarGift(new TL_stars.StarGift(0)));
  assert t.getLastEmojisHash()==0;
  t.list.gifts.add(new TL_stars.SavedStarGift(new TL_stars.StarGift(7)));
  long expected=t.getLastEmojisHash();
  assert expected!=0;
  t.list.gifts.add(new TL_stars.SavedStarGift(new TL_stars.StarGift(7)));
  assert t.getLastEmojisHash()==expected;
  t.list.gifts.add(new TL_stars.SavedStarGift(new TL_stars.StarGift(8)));
  assert t.getLastEmojisHash()!=expected;
  t.list=null;
  assert t.getLastEmojisHash()==0;
 }
}""")
