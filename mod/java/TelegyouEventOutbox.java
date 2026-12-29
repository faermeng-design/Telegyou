package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;

/** Durable receipts. Seal before sending, delete only acknowledged receipt keys. */
public final class TelegyouEventOutbox {
    private static SharedPreferences prefs(String account) {
        return ApplicationLoader.applicationContext.getSharedPreferences("telegyou_events_"+account, Context.MODE_PRIVATE);
    }
    private static JSONArray read(String account) throws Exception {
        return new JSONArray(prefs(account).getString("queue", "[]"));
    }
    private static void write(String account, JSONArray queue) throws Exception {
        if (!prefs(account).edit().putString("queue",queue.toString()).commit()) throw new java.io.IOException("Cannot persist quest events");
    }
    public static synchronized void add(String account,String type,String key) throws Exception {
        JSONArray queue=read(account);
        if (!"app_open".equals(type)) {
            for(int i=queue.length()-1;i>=0;i--) {
                JSONObject e=queue.getJSONObject(i);
                if(type.equals(e.optString("event_type")) && !e.optBoolean("sealed") && e.optInt("count")<50) {
                    e.put("count",e.optInt("count")+1);write(account,queue);return;
                }
            }
        } else {
            for(int i=0;i<queue.length();i++)if(key.equals(queue.getJSONObject(i).optString("event_key")))return;
        }
        queue.put(new JSONObject().put("event_type",type).put("event_key",key).put("count",1));
        write(account,queue);
    }
    public static synchronized JSONArray take(String account) throws Exception {
        JSONArray queue=read(account),batch=new JSONArray();
        for(int i=0;i<Math.min(10,queue.length());i++) {
            JSONObject e=queue.getJSONObject(i);e.put("sealed",true);
            batch.put(new JSONObject().put("event_type",e.getString("event_type")).put("event_key",e.getString("event_key")).put("count",e.getInt("count")));
        }
        if(batch.length()>0)write(account,queue);
        return batch;
    }
    public static synchronized void ack(String account,JSONArray sent) throws Exception {
        java.util.HashSet<String> keys=new java.util.HashSet<>();
        for(int i=0;i<sent.length();i++)keys.add(sent.getJSONObject(i).getString("event_key"));
        JSONArray queue=read(account),keep=new JSONArray();
        for(int i=0;i<queue.length();i++)if(!keys.contains(queue.getJSONObject(i).getString("event_key")))keep.put(queue.getJSONObject(i));
        write(account,keep);
    }
}
