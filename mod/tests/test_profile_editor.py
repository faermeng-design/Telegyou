import json
from pathlib import Path
import re
import subprocess
import tempfile
import unittest

MOD = Path(__file__).resolve().parents[1]


class ProfileEditorTest(unittest.TestCase):
    def test_placement_round_trip(self):
        editor = (MOD / 'java/TelegyouProfileEditor.java').read_text()
        function = editor[editor.index('    static int relative('):editor.index('    @Override public boolean onTouchEvent')]
        with tempfile.TemporaryDirectory() as folder:
            source = Path(folder, 'Coordinates.java')
            source.write_text('class Coordinates {\n' + function + """
                public static void main(String[] args) {
                    assert relative(0,0)==500;
                    for (int space : new int[]{1,72,152,280,360,1080,2160}) {
                        assert relative(-10,space)==0;
                        assert relative(space+10,space)==1000;
                        assert relative(space*.5f,space)==500;
                        for (int pos=0;pos<=1000;pos++) {
                            float offset=space*pos/1000f;
                            assert relative(offset,space)==pos;
                        }
                    }
                }
            }
            """)
            subprocess.run(['javac',str(source)],check=True)
            subprocess.run(['java','-ea','-cp',folder,'Coordinates'],check=True)

    def test_translations(self):
        dictionary = json.loads((MOD / 'i18n.json').read_text())
        for name in ('ProfileEditor','Nick','NickInventory','Placement'):
            code = (MOD / 'java' / ('Telegyou'+name+'.java')).read_text()
            for key in re.findall(r'"([^"\n]*[А-Яа-яЁё][^"\n]*)"',code):
                with self.subTest(name=name, key=key):
                    self.assertTrue(all(dictionary[key]))

    def test_confirmation_and_draft(self):
        editor = (MOD / 'java/TelegyouProfileEditor.java').read_text()
        self.assertIn('new JSONArray(original)',editor)
        self.assertIn('confirm(true)',editor)
        self.assertIn('confirm(false)',editor)
        self.assertEqual(editor.count('persist();'),1)
        confirm = editor.split('void confirm(boolean save)')[1].split('private void persist()')[0]
        self.assertIn('else persist();',confirm.split('.setPositiveButton(')[1])
        self.assertNotIn('"layout"',editor.split('private void persist()')[0])

    def test_offline_editor(self):
        source = (MOD / 'java/TelegyouProfileEditor.java').read_text()
        load = source.split('void load()')[1].split('private void begin(')[0]
        self.assertLess(load.index('begin('),load.index('TelegyouTestQuest.appearance'))
        self.assertIn('touched || dragging',load)
        self.assertNotIn('saveLocal(',source.split('private void persist()')[0])
        self.assertIn('if (!linked) return;',source.split('private void persist()')[1])
        native = (MOD / '117-appearance.sh').read_text()
        self.assertIn('telegyouEditor.dispatchTouchEvent(ev)',native)

    def test_drag_each_element(self):
        src = (MOD / 'java/TelegyouProfileEditor.java').read_text()
        gesture = src[src.index('    static int relative('):src.index('    void confirm(')].replace('@Override ','')
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder,'Drag.java')
            path.write_text("""
            class Drag {
                static class RectF {
                    float left, top;
                    RectF(float x,float y){left=x;top=y;}
                    float centerX(){return left+width()/2;}
                    float centerY(){return top+height()/2;}
                    float width(){return 400;}
                    float height(){return 200;}
                }
                static class MotionEvent {
                    static final int ACTION_DOWN=0,ACTION_MOVE=1,ACTION_UP=2,ACTION_CANCEL=3,ACTION_POINTER_DOWN=5;
                    int action; float x,y;
                    MotionEvent(int a,float b,float c){action=a;x=b;y=c;}
                    float getX(){return x;}
                    float getY(){return y;}
                    int getActionMasked(){return action;}
                }
                RectF[] spaces=new RectF[5],boxes=new RectF[5];
                Drag placement=this,host=this,hint=this;
                Object draft=new Object();
                float dx,dy;
                boolean touched,saving,dragging,guideX,guideY,preview;
                int selected,moves;
                int[] pos=new int[2];
                boolean hit(int i,float x,float y){return x>=boxes[i].left && x<boxes[i].left+30;}
                void select(int i){selected=i;}
                void put(int i,int v){pos[i]=v;}
                int dp(int v){return v;}
                boolean inBanner(float y){return true;}
                void changed(){moves++;}
                void requestDisallowInterceptTouchEvent(boolean b){}
                void setText(String s){}
                void refreshTelegyouPlacement(){}
                void invalidate(){}
            """+gesture+"""
                public static void main(String[] args) {
                    Drag d=new Drag();
                    for(int i=0;i<5;i++){
                        d.boxes[i]=new RectF(60*i,80);
                        d.spaces[i]=new RectF(0,60);
                    }
                    for(int i=0;i<5;i++){
                        d.onTouchEvent(new MotionEvent(0,60*i+10,85));
                        assert d.dragging && d.selected==i && d.touched;
                        d.onTouchEvent(new MotionEvent(1,110,165));
                        assert d.pos[0]==250 && d.pos[1]==500;
                        d.onTouchEvent(new MotionEvent(2,110,165));
                        assert !d.dragging && d.moves==i+1;
                    }
                    d.preview=true;
                    d.onTouchEvent(new MotionEvent(0,10,85));
                    assert !d.dragging;
                }
            }""")
            subprocess.run(['javac',str(path)],check=True)
            subprocess.run(['java','-ea','-cp',folder,'Drag'],check=True)
