package org.telegram.messenger;

import android.content.Context;
import android.text.TextUtils;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Telegyou: короткий пересказ сообщения с помощью мини-ИИ (облако + локальный алгоритм). */
public class TelegyouSummary {

    private static final HashSet<String> STOP = new HashSet<>(Arrays.asList(
            "и", "в", "во", "не", "что", "он", "на", "я", "с", "со", "как", "а", "то", "все", "она",
            "так", "его", "но", "да", "ты", "к", "у", "же", "вы", "за", "бы", "по", "только", "ее",
            "мне", "было", "вот", "от", "меня", "еще", "нет", "о", "из", "ему", "теперь", "когда",
            "даже", "ну", "вдруг", "ли", "если", "уже", "или", "ни", "быть", "был", "него", "до",
            "вас", "нибудь", "опять", "уж", "вам", "ведь", "там", "потом", "себя", "ничего", "ей",
            "может", "они", "тут", "где", "есть", "надо", "ней", "для", "мы", "тебя", "их", "чем",
            "the", "a", "an", "is", "are", "was", "were", "be", "been", "being", "have", "has",
            "had", "do", "does", "did", "will", "would", "could", "should", "may", "might", "to",
            "of", "in", "for", "on", "with", "at", "by", "from", "as", "into", "through", "that",
            "this", "it", "and", "or", "but", "if", "not", "you", "i", "we", "they", "he", "she",
            "і", "та", "в", "у", "на", "з", "із", "до", "не", "що", "як", "це", "він", "вона", "вони",
            "ми", "ви", "ти", "я", "але", "або", "чи", "бо", "від", "про", "при", "за", "для", "ще"
    ));

    public static boolean show(MessageObject msg) {
        return textOf(msg).length() > 0;
    }

    private static String textOf(MessageObject msg) {
        if (msg == null) {
            return "";
        }
        CharSequence cs = !TextUtils.isEmpty(msg.messageText) ? msg.messageText : msg.caption;
        if (cs == null && msg.messageOwner != null) {
            cs = msg.messageOwner.message;
        }
        return cs == null ? "" : cs.toString().trim();
    }

    public static void open(final BaseFragment fragment, final MessageObject msg) {
        if (fragment == null || fragment.getParentActivity() == null) {
            return;
        }
        final Context ctx = fragment.getParentActivity();
        final String text = textOf(msg);
        if (text.isEmpty()) {
            return;
        }

        final AlertDialog progress = new AlertDialog(ctx, AlertDialog.ALERT_TYPE_SPINNER);
        progress.setMessage(TelegyouLang.t("Анализирую сообщение..."));
        progress.setCanCancel(true);
        final boolean[] cancelled = {false};
        progress.setOnCancelListener(d -> cancelled[0] = true);
        progress.show();

        Utilities.globalQueue.postRunnable(() -> {
            String summary = summarizeRemote(text);
            if (summary == null || summary.trim().isEmpty()) {
                summary = summarizeLocal(text);
            }
            final String result = summary.trim();
            AndroidUtilities.runOnUIThread(() -> {
                if (cancelled[0]) {
                    return;
                }
                try {
                    progress.dismiss();
                } catch (Throwable ignored) {
                }
                showResult(fragment, ctx, result);
            });
        });
    }

    private static void showResult(final BaseFragment fragment, final Context ctx, final String summary) {
        try {
            ScrollView scroll = new ScrollView(ctx);
            TextView tv = new TextView(ctx);
            tv.setText(summary);
            tv.setTextSize(15.5f);
            tv.setLineSpacing(0, 1.2f);
            tv.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
            tv.setTextIsSelectable(true);
            int pad = AndroidUtilities.dp(20);
            tv.setPadding(pad, AndroidUtilities.dp(10), pad, AndroidUtilities.dp(10));
            scroll.addView(tv);

            AlertDialog.Builder b = new AlertDialog.Builder(ctx);
            b.setTitle(TelegyouLang.t("Короткий пересказ"));
            b.setView(scroll);
            b.setNeutralButton(TelegyouLang.t("Скопировать"), (d, w) -> {
                AndroidUtilities.addToClipboard(summary);
                try {
                    BulletinFactory.of(fragment).createCopyBulletin(TelegyouLang.t("Скопировано")).show();
                } catch (Throwable ignored) {
                }
            });
            b.setPositiveButton(TelegyouLang.t("Закрыть"), null);
            b.show();
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    private static String summarizeRemote(String text) {
        if (text.length() < 80) {
            return null;
        }
        HttpURLConnection conn = null;
        try {
            String input = text.length() > 3000 ? text.substring(0, 3000) : text;
            JSONObject body = new JSONObject();
            body.put("model", "openai");
            JSONArray msgs = new JSONArray();
            JSONObject sys = new JSONObject();
            sys.put("role", "system");
            sys.put("content", "Summarize the user's message in 1-3 very concise sentences in the same language as the original text. Output only the summary.");
            JSONObject usr = new JSONObject();
            usr.put("role", "user");
            usr.put("content", input);
            msgs.put(sys);
            msgs.put(usr);
            body.put("messages", msgs);

            conn = (HttpURLConnection) new URL("https://text.pollinations.ai/openai").openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(3500);
            conn.setReadTimeout(4500);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            byte[] bytes = body.toString().getBytes("UTF-8");
            try (OutputStream os = conn.getOutputStream()) {
                os.write(bytes);
            }
            if (conn.getResponseCode() != 200) {
                return null;
            }
            BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line);
            }
            br.close();
            JSONObject resp = new JSONObject(sb.toString());
            JSONArray choices = resp.optJSONArray("choices");
            if (choices != null && choices.length() > 0) {
                JSONObject m = choices.getJSONObject(0).optJSONObject("message");
                if (m != null) {
                    String content = m.optString("content", "").trim();
                    if (!content.isEmpty() && !content.startsWith("<")) {
                        return content;
                    }
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
        return null;
    }

    /** Локальный экстрактивный мини-ИИ (TF + позиция + значимые маркеры). */
    public static String summarizeLocal(String text) {
        if (text == null) {
            return "";
        }
        String clean = text.replaceAll("\\s+", " ").trim();
        if (clean.length() <= 140) {
            return clean;
        }

        ArrayList<String> sentences = new ArrayList<>();
        Matcher sm = Pattern.compile("[^.!?\\n]+(?:[.!?]+|$)").matcher(text.trim());
        while (sm.find()) {
            String s = sm.group().replaceAll("\\s+", " ").trim();
            if (s.length() > 3) {
                sentences.add(s);
            }
        }
        if (sentences.size() <= 1) {
            int cut = clean.lastIndexOf(' ', 160);
            if (cut < 60) {
                cut = 160;
            }
            return clean.substring(0, Math.min(clean.length(), cut)).trim() + "…";
        }

        HashMap<String, Integer> freq = new HashMap<>();
        Pattern wp = Pattern.compile("[\\p{L}\\p{N}]{2,}");
        for (String s : sentences) {
            Matcher wm = wp.matcher(s.toLowerCase(Locale.ROOT));
            while (wm.find()) {
                String w = wm.group();
                if (!STOP.contains(w)) {
                    Integer c = freq.get(w);
                    freq.put(w, c == null ? 1 : c + 1);
                }
            }
        }

        int n = sentences.size();
        double[] scores = new double[n];
        for (int i = 0; i < n; i++) {
            String s = sentences.get(i);
            double score = 0;
            int words = 0;
            Matcher wm = wp.matcher(s.toLowerCase(Locale.ROOT));
            while (wm.find()) {
                words++;
                Integer c = freq.get(wm.group());
                if (c != null) {
                    score += c;
                }
            }
            if (words > 0) {
                score /= Math.sqrt(words);
            }
            if (i == 0) {
                score *= 1.35;
            } else if (i == n - 1) {
                score *= 1.15;
            }
            if (s.matches(".*\\d+.*")) {
                score *= 1.15;
            }
            scores[i] = score;
        }

        int target = Math.min(3, Math.max(1, (int) Math.ceil(n * 0.35)));
        boolean[] picked = new boolean[n];
        for (int k = 0; k < target; k++) {
            int best = -1;
            for (int i = 0; i < n; i++) {
                if (!picked[i] && (best < 0 || scores[i] > scores[best])) {
                    best = i;
                }
            }
            if (best >= 0) {
                picked[best] = true;
            }
        }

        StringBuilder out = new StringBuilder();
        for (int i = 0; i < n; i++) {
            if (picked[i]) {
                if (out.length() > 0) {
                    out.append(" ");
                }
                out.append(sentences.get(i));
            }
        }
        return out.toString().trim();
    }
}
