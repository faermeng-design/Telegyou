"""Run the motion curve and APK redirect checks on the JVM without Android or network."""
from pathlib import Path
import subprocess
import tempfile
import unittest

MOD = Path(__file__).resolve().parents[1]


def run_java(code):
    with tempfile.TemporaryDirectory() as tmp:
        path = Path(tmp, "Test.java")
        path.write_text(code)
        subprocess.run(["javac", str(path)], check=True)
        subprocess.run(["java", "-ea", "-cp", tmp, "Test"], check=True)


class Update403(unittest.TestCase):
    def test_motion(self):
        src = (MOD / "java/TelegyouPlacement.java").read_text()
        curve = src[src.index("    static float weight("):src.index("    private float mix;")]
        run_java("class Test {\n" + curve + """
            public static void main(String[] args) {
                assert weight(0,0,0)==0 && weight(1,0,0)==1;
                assert weight(1,1,0)==0 && weight(1,0,1)==0;
                assert weight(1,.5f,0)==.5f;
                assert photoProgress(-1,0)==0;
                assert photoProgress(.12f,0)==.12f;
                assert photoProgress(.5f,0)==.33f;
                assert photoProgress(.1f,1)==1f;
                float last=0;
                for (int i=0;i<=1000;i++) {
                    float t=i/1000f, a=weight(t,0,0), b=weight(1,1-t,0);
                    assert a>=last && a-last<.0016f;
                    assert Math.abs(a-b)<.00001f;
                    last=a;
                }
            }
        }""")

    def test_update_redirects(self):
        src = (MOD / "java/TelegyouUpdater.java").read_text()
        method = src[src.index("    private static HttpURLConnection releaseFile"):src.index("    private static void download(")]
        run_java("""
        import java.io.*;
        import java.net.*;
        class Test {
            static void check(boolean ok) throws IOException { if(!ok) throw new IOException(); }
            static int opened;
            static String redirect;
            static class Mock extends HttpURLConnection {
                Mock(URL url){super(url);opened++;}
                public void disconnect(){}
                public boolean usingProxy(){return false;}
                public void connect(){}
                public int getResponseCode(){return url.getHost().equals("github.com") ? 302 : 200;}
                public String getHeaderField(String key){return redirect;}
            }
        """ + method + """
            public static void main(String[] args) throws Exception {
                URL.setURLStreamHandlerFactory(proto -> new URLStreamHandler(){
                    protected URLConnection openConnection(URL url){return new Mock(url);}
                });
                String source="https://github.com/faermeng-design/Telegyou/releases/download/test/standard.apk";
                redirect="https://release-assets.githubusercontent.com/test";
                assert releaseFile(source).getResponseCode()==200 && opened==2;
                for (String target : new String[]{"http://github.com/", "https://github.com.example.org/",
                        "https://example.org@github.com/", "https://github.com:8080/", null, source}) {
                    redirect=target;
                    opened=0;
                    try { releaseFile(source); throw new AssertionError(); }
                    catch(IOException expected) { assert opened==(target==source ? 5 : 1); }
                }
            }
        }""")

    def test_edge_budget(self):
        src=(MOD/'java/TelegyouEdgeClient.java').read_text()
        rules=src[src.index('    private static final long SNAPSHOT_TTL_MS'):src.index('    private static SharedPreferences cachePrefs()')]
        gate=src[src.index('    private static void fetchSnapshotAsync'):src.index('        EXEC.execute(() -> {',src.index('    private static void fetchSnapshotAsync'))]
        run_java("""
        import java.util.*;
        class Test {
            static class JSONObject {}
            static class TelegyouTestQuest { interface Callback {void done(JSONObject obj, Throwable err);} }
            static class SystemClock {
                static long time;
                static long elapsedRealtime(){return time;}
            }
            static class AndroidUtilities {static void runOnUIThread(Runnable r){r.run();}}
            static final List<TelegyouTestQuest.Callback> waiters=new ArrayList<>();
            static final Object LOCK=new Object();
            static boolean fetchInFlight,forcePending;
            static long freshUntilElapsed,retryAfterElapsed;
            static JSONObject cachedSnapshot;
            static int requests,callbacks;
        """+rules+gate+"""
                requests++;
            }
            static void done(JSONObject snap,Throwable e){callbacks++;}
            public static void main(String[] args){
                for (long t=0;t<DAY_MS;t+=1000){
                    SystemClock.time=t;
                    fetchSnapshotAsync(false,null);
                    if (fetchInFlight) {
                        fetchSnapshotAsync(false,Test::done);
                        assert waiters.size()==1;
                        waiters.clear();
                        fetchInFlight=false;
                        cachedSnapshot=new JSONObject();
                        freshUntilElapsed=t+SNAPSHOT_TTL_MS;
                    }
                }
                assert requests==12;
                assert remaining(2000,500,1800)==1500;
                assert remaining(2000,2500,1800)==0;
                assert remaining(2000,0,1800)==0;
                assert backoff(0,true,DAY_MS-123)==123;
                assert backoff(0,false,0)==120000;
                assert backoff(10,false,0)==1800000;
                quotaUntilElapsed=DAY_MS+100;
                fetchSnapshotAsync(false,Test::done);
                cachedSnapshot=null;
                fetchSnapshotAsync(false,Test::done);
                assert requests==13 && callbacks==1 && fetchInFlight;
                fetchInFlight=false;
                waiters.clear();
                quotaUntilElapsed=0;
                retryAfterElapsed=DAY_MS+200;
                fetchSnapshotAsync(false,Test::done);
                assert requests==13 && callbacks==2;
            }
        }""")

    def test_snapshot_failover(self):
        src=(MOD/'java/TelegyouEdgeClient.java').read_text()
        method=src[src.index('    private static final String STANDBY_URL'):src.index('    private static void fetchSnapshotAsync')]
        run_java("""
        import java.net.*;
        class Test {
            static boolean paused, stale;
            static String cachedEtag="primary";
            static Object cachedSnapshot=new Object();
            static int status, requests;
            static boolean quotaPaused(){return paused;}
            static void pauseOnLimit(HttpURLConnection c,int code){paused=code==429;}
            static HttpURLConnection openEdge(String url,String method)throws Exception{
                requests++;
                return new HttpURLConnection(new URL(url)){
                    public void connect(){}
                    public void disconnect(){}
                    public boolean usingProxy(){return false;}
                    public int getResponseCode()throws java.io.IOException{
                        if(status<0)throw new java.io.IOException();
                        return status;
                    }
                    public String getHeaderField(String key){return stale?"D1-FALLBACK":null;}
                };
            }
        """+method+"""
            public static void main(String[] args)throws Exception{
                String base="https://primary.example";
                status=304;
                assert openSnapshot(base,false).getRequestProperty("If-None-Match").equals("primary");
                for(int code:new int[]{-1,522,200,429}){
                    stale=code==200;
                    status=code;
                    HttpURLConnection c=openSnapshot(base,false);
                    assert c.getURL().toString().equals(STANDBY_URL);
                    assert c.getRequestProperty("If-None-Match")==null;
                    assert c.getRequestProperty("Authorization")==null;
                    assert !c.getInstanceFollowRedirects();
                }
                assert !paused;
                paused=true; status=200; requests=0;
                assert openSnapshot(base,false).getURL().toString().startsWith(base);
                assert requests==1;
            }
        }""")
