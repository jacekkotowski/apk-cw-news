package pl.cwnews;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.net.Uri;
import android.os.PowerManager;
import android.provider.Settings;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.MediaRecorder;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.FrameLayout;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    private static final int BG = Color.rgb(16, 34, 44), LIST = 60, PICK_STORY = 7;
    private WebView web;
    private SharedPreferences prefs;
    private Db db;
    // The live contact with a partner on the band, kept here so that it can be logged when it ends.
    private final Object liveLock = new Object();
    private Live contact;
    private double contactKhz;
    /** The lesson the live contact belongs to (Lesson kinds), or -1. */
    private int lessonKind = -1;
    /** Whether the live contact is the stranger (the last step), whom the Elmer asks about at the next sked. */
    private boolean skedStranger;
    private String summary = "";
    /** The Elmer's step that ended last, for the page's Next and Again under its summary; 0 after any other contact. */
    private int skedAfter;
    /** The lesson of words just ended (for Again on the card after it), or 0. */
    private int wordsAfter;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        prefs = getSharedPreferences("cw", MODE_PRIVATE);
        // A new install sends with the paddle on the screen; an install from before 2.13 keeps typing unless changed.
        if (!prefs.contains("sendwith") && !prefs.getAll().isEmpty()) prefs.edit().putInt("sendwith", Profile.TYPING).apply();
        CwService.dial = prefs.getFloat("dial", (float) Band.NEWS);
        CwService.rit = 0;   // RIT is no longer offered: Net puts the dial on the station
        prefs.edit().putInt("realwx", 0).apply();
        db = Db.get(this);
        web = new WebView(this);
        web.setBackgroundColor(BG);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setBlockNetworkLoads(true);
        web.addJavascriptInterface(new Bridge(), "Android");
        // A WebView ignores its own padding, so the system-bar insets go on a parent layout.
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(BG);
        root.addView(web, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        if (Build.VERSION.SDK_INT >= 30) {
            root.setOnApplyWindowInsetsListener((View v, WindowInsets i) -> {
                android.graphics.Insets p = i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime() | WindowInsets.Type.displayCutout());
                v.setPadding(p.left, p.top, p.right, p.bottom);
                return WindowInsets.CONSUMED;
            });
        } else {
            root.setFitsSystemWindows(true);
        }
        setContentView(root);
        web.loadUrl("file:///android_asset/index.html");
        RefreshJob.schedule(this, prefs.getInt("refresh", 30));
    }

    private Elmer.Memory elmerMemory() { return Elmer.Memory.load(prefs.getString("elmerMem", "")); }

    /** Keeps what the Elmer remembers, and his sending speed on the band. */
    private void saveElmer(Elmer.Memory m) {
        m.day = System.currentTimeMillis() / 86400000L;
        prefs.edit().putString("elmerMem", m.save()).putInt("skeds", m.done).apply();
        Band b = CwService.band;
        if (b != null && b.elmer() != null) b.setElmer(b.elmer(), CwService.elmerWpm(prefs), m.effFor(prefs.getInt("eff", 12), CwService.elmerWpm(prefs)));
    }

    /** The user's own station from the saved settings. */
    private Profile profile() {
        Profile d = Profile.defaults();
        return new Profile(prefs.getString("mycall", d.call), prefs.getString("myname", d.name), prefs.getString("myqth", d.qth), prefs.getString("myrig", d.rig), prefs.getString("myant", d.ant),
            prefs.getInt("power", d.power), prefs.getInt("sendwpm", d.sendWpm), prefs.getInt("manners", d.manners), prefs.getInt("sendwith", d.sendWith));
    }

    /** Logs the live contact, if any user over was made, and prepares the short summary the page shows. No score. */
    private void finishContact() {
        synchronized (liveLock) {
            Live p = contact;
            if (p == null) return;
            contact = null;
            CwService.split = Double.NaN;
            long now = System.currentTimeMillis();
            Regulars regs = CwService.regulars;
            int lesson = lessonKind; lessonKind = -1;
            boolean stranger = skedStranger; skedStranger = false;
            skedAfter = 0; wordsAfter = 0;
            if (p instanceof Elmer.Practice) {
                Elmer.Practice w = (Elmer.Practice) p;
                w.record();
                saveElmer(w.m);
                summary = w.summary();
                if (!summary.isEmpty()) wordsAfter = w.p;
                return;
            }
            if (p instanceof Elmer.Sked) {
                Elmer.Sked k = (Elmer.Sked) p;
                Elmer.Memory m = k.m;
                k.record();
                saveElmer(m);
                summary = k.summary();
                if (!summary.isEmpty()) skedAfter = k.sked();
                return;
            }
            if (p instanceof Lesson && ((Lesson) p).elmer != null) {
                Lesson ls = (Lesson) p;
                Elmer.Memory m = elmerMemory();
                boolean ok = ls.complete();
                String t = Elmer.TITLE[Elmer.RELAY - 1];
                if (ls.userOvers() > 0) { m.last = Elmer.RELAY; m.hard.clear(); if (ok) { m.finish(Elmer.RELAY); m.star(Elmer.RELAY, true); } saveElmer(m); skedAfter = Elmer.RELAY; }
                summary = !ok ? (ls.userOvers() == 0 ? "" : t + " with " + ls.elmer.call + " ended early. That is fine: he is on 7028 any time.")
                    : t + " with " + ls.elmer.call + ": done, you relayed the message and the answer." + Elmer.nextLine(m);
                return;
            }
            if (p instanceof Lesson) {
                Lesson ls = (Lesson) p;
                boolean ok = ls.complete();
                if (ok) prefs.edit().putInt("lessons", prefs.getInt("lessons", 0) | (1 << ls.kind)).apply();
                summary = !ok ? "" : ls.kind == Lesson.RELAY ? "Lesson 7 done: you relayed the message and the answer. Well done."
                    : "Lesson " + (ls.kind + 1) + " done: " + ls.firstTry() + " of " + ls.size() + " right the first time." + (ls.kind + 1 < Lesson.COUNT ? " Next: " + Lesson.TITLE[ls.kind + 1] + "." : "");
                return;
            }
            if (p instanceof Emcomm) {
                // The exercise: in the log as a contact with net control once the user checked in (Contact.ref names it).
                Emcomm em = (Emcomm) p;
                Partner.Contact c = em.result();
                if (em.checkedIn() && c.overs > 0) {
                    Logbook.Rec r = new Logbook.Rec();
                    r.at = now; r.call = c.call; r.name = c.name; r.qth = c.qth; r.sent = c.rstSent; r.rcvd = c.rstRcvd; r.khz = contactKhz; r.complete = c.complete; r.overs = c.overs;
                    r.power = c.power; r.myPower = profile().power; r.site = c.site; r.ref = c.ref; r.regular = false;
                    db.addLog(r);
                }
                summary = em.summary();
                return;
            }
            if (p instanceof Pileup) {
                Pileup pu = (Pileup) p;
                logPile(pu.takeLogged(true), now);
                int n = pu.worked();
                summary = n == 0 ? "" : "Pile-up: " + n + (n == 1 ? " contact" : " contacts") + " in the log. Thank you for the activation.";
                return;
            }
            Partner.Contact c = p.result();
            if (stranger && c.overs > 0) {
                Elmer.Memory m = elmerMemory();
                m.debrief = Elmer.debrief(c);
                m.last = Elmer.STRANGER; m.hard.clear();
                if (c.complete) { m.finish(Elmer.STRANGER); m.star(Elmer.STRANGER, true); }
                saveElmer(m);
                skedAfter = Elmer.STRANGER;
            }
            if (lesson >= 0 && c.complete) prefs.edit().putInt("lessons", prefs.getInt("lessons", 0) | (1 << lesson)).apply();
            int reg = regs == null ? -1 : regs.index(c.call);
            if (c.overs > 0) {
                Logbook.Rec r = new Logbook.Rec();
                r.at = now; r.call = c.call; r.name = c.name; r.qth = c.qth; r.sent = c.rstSent; r.rcvd = c.rstRcvd; r.khz = contactKhz; r.complete = c.complete; r.overs = c.overs;
                r.power = c.power; r.myPower = profile().power; r.site = c.site; r.ref = c.ref; r.regular = reg >= 0;
                db.addLog(r);
            }
            // A regular remembers the user after a finished contact: what they were told this time, or what they knew.
            if (reg >= 0 && c.complete) {
                regs.remember(reg, now, c.yourName, c.yourQth, c.yourRig, c.yourWx);
                prefs.edit().putString("regmem", regs.memoryJson()).apply();
            }
            String who = c.call + (c.name.isEmpty() ? "" : " (" + c.name + (c.qth.isEmpty() ? "" : ", " + c.qth) + ")");
            summary = c.complete
                ? "Contact with " + who + ". You sent " + (c.rstSent.isEmpty() ? "no report" : c.rstSent) + " and received " + (c.rstRcvd.isEmpty() ? "none" : c.rstRcvd) + ". Thank you for the contact."
                : c.overs == 0 ? "" : "Contact with " + who + " ended early. That is fine; it is in the log as not finished.";
            if (stranger && c.overs > 0) summary += " " + CwService.elmer(prefs).call + " will ask you about it at your next sked on 7028.";
        }
    }

    /** The contacts of the user's own pile-up go into the log one by one, as they are made. */
    private void logPile(java.util.List<Partner.Contact> l, long now) {
        Regulars regs = CwService.regulars;
        int myPower = profile().power;
        for (Partner.Contact c : l) {
            Logbook.Rec r = new Logbook.Rec();
            r.at = now; r.call = c.call; r.name = c.name; r.qth = c.qth; r.sent = c.rstSent; r.rcvd = c.rstRcvd; r.khz = contactKhz; r.complete = c.complete; r.overs = c.overs;
            r.power = c.power; r.myPower = myPower; r.site = c.site; r.ref = c.ref; r.regular = regs != null && regs.index(c.call) >= 0;
            db.addLog(r);
        }
    }

    /** Feedback on sending: measures a keyed over and keeps the last 30 in the settings. */
    private void noteHand(KeyDecoder d, int with) {
        int n = d.marks();
        if (n < 8) return;
        double[] m = new double[n], g = new double[n - 1];
        for (int i = 0; i < n; i++) { m[i] = d.markEndMs(i) - d.markStartMs(i); if (i + 1 < n) g[i] = d.markStartMs(i + 1) - d.markEndMs(i); }
        Hand.Over o = Hand.measure(m, g, d.text(), with, System.currentTimeMillis());
        if (o == null) return;
        synchronized (handLock) {
            java.util.List<Hand.Over> h = Hand.parseAll(prefs.getString("hand", ""));
            h.add(o);
            prefs.edit().putString("hand", Hand.saveAll(h)).apply();
        }
    }
    private final Object handLock = new Object();

    private boolean online() {
        ConnectivityManager cm = getSystemService(ConnectivityManager.class);
        Network n = cm.getActiveNetwork();
        NetworkCapabilities c = n == null ? null : cm.getNetworkCapabilities(n);
        return c != null && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }

    private void service(String action, long id) {
        Intent i = new Intent(this, CwService.class).setAction(action).putExtra("id", id);
        startForegroundService(i);
    }

    private void askNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
    }


    // ---- the key, heard through the microphone ----

    /**
     * Listens to the buzzer of the user's key, only while the page asks for it and the app is on screen. The sound is
     * analysed here and never stored or sent. It feeds the receiver's ducking, and at the end of an over gives the
     * decoded text to the live partner.
     */
    private final class Mic implements Runnable {
        static final int RATE = 16000, BLOCK = 320;
        private AudioRecord rec;
        private Thread thread;
        private volatile boolean run;
        final KeyEar ear = new KeyEar(RATE);
        final KeyDecoder[] decoder = {new KeyDecoder(15, null)};
        private final float[][] cap = new float[3][];
        private final int[] capN = new int[3];
        private volatile int capKind = -1, capWant;
        volatile String heard = "", status = "";
        volatile boolean keyDown;
        private volatile long warmEnd;
        volatile boolean learning, calibrating;
        private boolean bandFresh;
        private volatile String warmText = "";
        private long samples;
        private String lastJson = "", lastText = "";
        private int quietBlocks;

        boolean running() { return run; }

        synchronized boolean start() {
            if (run) return true;
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { status = "Microphone permission is needed."; return false; }
            try {
                String raw = ((AudioManager) getSystemService(AUDIO_SERVICE)).getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED);
                int source = "true".equals(raw) ? MediaRecorder.AudioSource.UNPROCESSED : MediaRecorder.AudioSource.VOICE_RECOGNITION;
                int min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
                rec = new AudioRecord(source, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(min, RATE));
                if (rec.getState() != AudioRecord.STATE_INITIALIZED) { rec.release(); rec = null; status = "The microphone could not be opened."; return false; }
                rec.startRecording();
            } catch (RuntimeException e) { status = "The microphone could not be opened."; return false; }
            String saved = prefs.getString("keycal", "");
            if (!saved.isEmpty()) ear.restore(saved);
            decoder[0] = new KeyDecoder(prefs.getInt("sendwpm", 15), KeyDecoder.Fist5.parse(prefs.getString("fist5", "")));
            run = true; samples = 0; status = "";
            thread = new Thread(this, "mic");
            thread.start();
            runOnUiThread(() -> getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));
            return true;
        }

        synchronized void stop() {
            run = false;
            if (thread != null) { try { thread.join(500); } catch (InterruptedException ignored) { } thread = null; }
            if (rec != null) { try { rec.stop(); } catch (RuntimeException ignored) { } rec.release(); rec = null; }
            CwService.Engine_key(false);
            keyDown = false;
            runOnUiThread(() -> getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));
        }

        /** Records seconds of sound for one calibration step: 0 key held, 1 room quiet, 2 band playing. */
        String record(int kind, double seconds) {
            if (!start()) return status;
            if (kind == 0) bandFresh = false;
            if (kind == 2) bandFresh = true;
            cap[kind] = new float[(int) (seconds * RATE)]; capN[kind] = 0; capWant = cap[kind].length; capKind = kind;
            return "";
        }
        boolean recording() { return capKind >= 0; }
        boolean have(int kind) { return cap[kind] != null && capN[kind] >= cap[kind].length; }
        boolean calibrate() {
            if (!have(0) || !have(1)) return false;
            calibrating = true;
            boolean ok = ear.calibrate(cap[0], capN[0], cap[1], capN[1], bandFresh && have(2) ? cap[2] : null, bandFresh && have(2) ? capN[2] : 0);
            if (ok) prefs.edit().putString("keycal", ear.save()).apply();
            calibrating = false;
            return ok;
        }
        void warm(boolean on) { warmEnd = on ? System.currentTimeMillis() + 60000 : 0; warmText = ""; decoder[0].reset(); heard = ""; }

        @Override public void run() {
            short[] blk = new short[BLOCK];
            float[] f = new float[BLOCK];
            KeyEar.Listener l = (down, sample) -> {
                keyDown = down;
                Band b = CwService.band;
                // While the partner is sending, what the user keys is not an answer: it only mutes the receiver.
                if (b == null || !b.liveSending()) decoder[0].key(down, sample * 1000.0 / RATE);
                CwService.Engine_key(down);
                heard = decoder[0].text();
            };
            while (run) {
                int n = rec.read(blk, 0, BLOCK);
                if (n <= 0) { if (n < 0) { status = "The microphone stopped."; break; } continue; }
                for (int i = 0; i < n; i++) f[i] = blk[i] / 32768f;
                int ck = capKind;
                if (ck >= 0) {
                    int take = Math.min(n, cap[ck].length - capN[ck]);
                    System.arraycopy(f, 0, cap[ck], capN[ck], take); capN[ck] += take;
                    if (capN[ck] >= cap[ck].length) capKind = -1;
                    continue;
                }
                if (calibrating || !ear.ready()) { samples += n; continue; }
                ear.process(f, n, l);
                samples += n;
                if (++quietBlocks % 5 == 0) overCheck();
            }
        }

        private void overCheck() {
            KeyDecoder d = decoder[0];
            double now = samples * 1000.0 / RATE;
            long we = warmEnd;
            if (learning) return;
            if (we > 0) {
                warmText = d.text();
                if (System.currentTimeMillis() > we) { warmEnd = 0; }
                return;
            }
            if (d.marks() == 0 || !d.overEnded(now, prefs.getInt("manners", 0))) return;
            Band b = CwService.band;
            Live p = b == null ? null : b.livePartner();
            lastJson = d.timingsJson(""); lastText = d.text();
            noteHand(d, Hand.KEY);
            if (p != null) {
                double wpm = Math.max(5, Math.min(40, d.wpm()));
                b.userOver(Heard.parse(d.letters(), p.expect()), (d.lastUpMs() - d.markStartMs(0)) / 1000.0, wpm, CwService.txKhz(), 0);
            }
            d.reset();
            heard = "";
            sent = lastText;
        }
        volatile String sent = "";
        String warmText() { return warmText; }
        boolean warming() { return warmEnd > 0; }
        String lastJson() { return lastJson; }
    }
    private Mic mic;
    private Mic mic() { if (mic == null) mic = new Mic(); return mic; }

    // ---- the paddle on the screen ----

    /**
     * Two paddles on the screen and an iambic keyer (Paddle) with its own small, low-latency sound output, so the
     * sidetone follows your fingers. The keyer runs inside the audio loop, so dits and dahs are exact; touch and
     * output latency only delay the start. It runs only while the page asks for it (Band tab, a contact, "Paddle").
     * The audio thread never waits on a lock: key events go through a queue to a second thread that reads them,
     * like the microphone key, and gives the over to the partner when it ends.
     */
    private final class Keyer implements Runnable {
        private AudioTrack track;
        private Thread audio, reader;
        private volatile boolean run;
        private volatile Paddle paddle;
        private int rate, burst;
        private KeyDecoder decoder;
        private final java.util.concurrent.ConcurrentLinkedQueue<double[]> events = new java.util.concurrent.ConcurrentLinkedQueue<>();
        volatile String heard = "", sent = "";
        volatile boolean keyDown;
        volatile int latencyMs;
        private volatile double pitch = 600, gain = 0.2;
        private volatile boolean vibrate = true, sounder;
        private Sounder snd;
        private android.os.Vibrator vib;
        private android.os.Handler haptic;
        private android.os.HandlerThread hapticThread;
        private final Runnable buzz = () -> {
            android.os.Vibrator v = vib;
            if (v != null) try { v.vibrate(android.os.VibrationEffect.createOneShot(8, android.os.VibrationEffect.DEFAULT_AMPLITUDE)); } catch (RuntimeException ignored) { }
        };

        boolean running() { return run; }

        /** Reads speed, mode, paddle side, pitch, volume and vibration from the settings; also while running. */
        void apply() {
            Paddle p = paddle;
            if (p != null) { p.setWpm(profile().sendWpm); p.setMode(prefs.getInt("kmode", Paddle.IAMBIC_B)); p.setSwap(prefs.getInt("kswap", 0) == 1); }
            pitch = prefs.getInt("pitch", 600);
            // As loud as the sidetone of typed text in the band's mix.
            gain = Engine.CW_PEAK * Engine.SIDETONE * prefs.getInt("volume", 80) / 100.0;
            vibrate = prefs.getInt("kvib", 1) == 1;
            sounder = prefs.getInt("relay", 0) == 1;
        }

        synchronized void start() {
            if (run) return;
            try {
                AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
                rate = AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC);
                String fpb = am.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER);
                burst = fpb == null ? 192 : Math.max(32, Math.min(1024, Integer.parseInt(fpb)));
                int min = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT);
                track = new AudioTrack.Builder()
                    .setAudioAttributes(new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_GAME)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                    .setBufferSizeInBytes(Math.max(min, 4 * burst * 4))
                    .setTransferMode(AudioTrack.MODE_STREAM).build();
                if (track.getState() != AudioTrack.STATE_INITIALIZED) { track.release(); track = null; return; }
                // Start with two bursts queued and grow only if the sound breaks up (as low-latency audio libraries do).
                track.setBufferSizeInFrames(2 * burst);
                track.play();
            } catch (RuntimeException e) { if (track != null) { track.release(); track = null; } return; }
            vib = (android.os.Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (vib != null && !vib.hasVibrator()) vib = null;
            hapticThread = new android.os.HandlerThread("keyer-haptic"); hapticThread.start();
            haptic = new android.os.Handler(hapticThread.getLooper());
            paddle = new Paddle(rate, profile().sendWpm);
            snd = new Sounder(rate, System.nanoTime());
            decoder = new KeyDecoder(profile().sendWpm, null);
            events.clear(); heard = ""; keyDown = false;
            apply();
            run = true;
            audio = new Thread(this, "keyer-audio"); audio.setPriority(Thread.MAX_PRIORITY); audio.start();
            reader = new Thread(this::read, "keyer-read"); reader.start();
        }

        synchronized void stop() {
            run = false;
            Paddle p = paddle;
            if (p != null) p.releaseAll();
            if (audio != null) { try { audio.join(500); } catch (InterruptedException ignored) { } audio = null; }
            if (reader != null) { try { reader.join(500); } catch (InterruptedException ignored) { } reader = null; }
            if (track != null) { try { track.stop(); } catch (RuntimeException ignored) { } track.release(); track = null; }
            if (hapticThread != null) { hapticThread.quitSafely(); hapticThread = null; haptic = null; }
            CwService.Engine_key(false);
            keyDown = false;
        }

        void press(boolean left, boolean down) { Paddle p = paddle; if (p != null && run) p.press(left, down); }

        @Override public void run() {
            float[] buf = new float[burst];
            final Paddle p = paddle;
            final int r = rate;
            Paddle.Listener l = (down, sample) -> {
                keyDown = down;
                CwService.Engine_key(down);
                events.add(new double[]{down ? 1 : 0, sample * 1000.0 / r});
                android.os.Handler h = haptic;
                if (down && vibrate && h != null) h.post(buzz);
            };
            int under = 0;
            while (run) {
                p.render(buf, buf.length, pitch, gain, l, sounder ? snd : null);
                int off = 0;
                while (off < buf.length && run) {
                    int n = track.write(buf, off, buf.length - off, AudioTrack.WRITE_BLOCKING);
                    if (n < 0) { run = false; break; }
                    off += n;
                }
                int u = track.getUnderrunCount();
                if (u > under) {
                    under = u;
                    int now = track.getBufferSizeInFrames();
                    if (now + burst <= track.getBufferCapacityInFrames()) track.setBufferSizeInFrames(now + burst);
                }
                latencyMs = (int) Math.round(1000.0 * track.getBufferSizeInFrames() / r);
            }
            if (keyDown) { keyDown = false; CwService.Engine_key(false); }
        }

        /** Reads the key events, shows what was read, and gives a finished over to the partner. */
        private void read() {
            KeyDecoder d = decoder;
            while (run) {
                try { Thread.sleep(50); } catch (InterruptedException e) { break; }
                Band b = CwService.band;
                boolean partnerSending = b != null && b.liveSending();
                double[] e;
                boolean changed = false;
                while ((e = events.poll()) != null) {
                    boolean down = e[0] == 1;
                    // While the partner is sending, what you key is not an answer: it only mutes the receiver.
                    if (down && partnerSending) continue;
                    d.key(down, e[1]);
                    changed = true;
                }
                Paddle p = paddle;
                // The keyer's dot, so only the user's spacing is read; it follows a change of speed while running.
                if (p != null) d.keyerDot(p.dotSamples() * 1000.0 / rate);
                if (changed) heard = d.text();
                double now = p == null ? 0 : p.sample() * 1000.0 / rate;
                if (d.marks() == 0 || !d.overEnded(now, prefs.getInt("manners", 0))) continue;
                Live partner = b == null ? null : b.livePartner();
                String text = d.text();
                noteHand(d, Hand.PADDLE);
                if (partner != null) b.userOver(Heard.parse(d.letters(), partner.expect()), (d.lastUpMs() - d.markStartMs(0)) / 1000.0, profile().sendWpm, CwService.txKhz(), 0);
                d.reset();
                heard = "";
                sent = text;
            }
        }
    }
    private Keyer keyer;
    private Keyer keyer() { if (keyer == null) keyer = new Keyer(); return keyer; }

    @Override protected void onPause() { if (mic != null) mic.stop(); if (keyer != null) keyer.stop(); super.onPause(); }
    /** The microphone and the paddle were stopped in onPause; the page asks for them again on its next tick. */
    @Override protected void onResume() { super.onResume(); checkKilled(); if (web != null) web.evaluateJavascript("typeof padWanted!=='undefined'&&(padWanted=false,micWanted=false)", null); }
    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] results) { super.onRequestPermissionsResult(code, perms, results); }

    /**
     * The audio was playing when this process ended, and nobody pressed Stop: Android (or the phone maker's battery
     * saver) closed the app. Android 11 and later keep the reason; the page shows it once.
     */
    private void checkKilled() {
        if (CwService.running || !prefs.getBoolean("playing", false)) return;
        String why = "Android or the phone's battery saver closed the app.";
        long at = System.currentTimeMillis();
        boolean kill = true;
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                java.util.List<ApplicationExitInfo> l = getSystemService(ActivityManager.class).getHistoricalProcessExitReasons(null, 0, 1);
                if (!l.isEmpty()) { ApplicationExitInfo x = l.get(0); at = x.getTimestamp(); why = exitText(x.getReason(), x.getDescription()); kill = byPowerSaving(x.getReason()); }
            } catch (RuntimeException ignored) { }
        }
        prefs.edit().putBoolean("playing", false).putString("stopWhy", why).putLong("stopAt", at).putBoolean("stopKill", kill).apply();
    }

    static String exitText(int reason, String desc) {
        switch (reason) {
            case 1: return "The app closed itself.";
            case 3: return "Android closed the app to free memory.";
            case 4: case 5: return "The app crashed" + (desc == null || desc.isEmpty() ? "." : ": " + desc);
            case 6: return "The app stopped responding and Android closed it.";
            case 8: return "A permission was changed, so Android closed the app.";
            case 9: return "Android stopped the app for using too much power in the background.";
            case 10: return "The app was closed from the recent apps or from Settings.";
            case 11: return "The app was force-stopped.";
            case 15: case 16: return "The app was updated, which closes it.";
            default: return "Android or the phone's battery saver closed the app.";
        }
    }

    /** Reasons the battery and memory limits can be behind: low memory, signalled, too much power, swiped, other, frozen, unknown. */
    static boolean byPowerSaving(int reason) { return reason == 0 || reason == 2 || reason == 3 || reason == 9 || reason == 10 || reason == 13 || reason == 14; }

    private boolean batteryFree() {
        try { return getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName()); }
        catch (RuntimeException e) { return false; }
    }

    class Bridge {
        @JavascriptInterface public String state() {
            try {
                JSONObject o = new JSONObject();
                o.put("status", CwService.status); o.put("title", CwService.title); o.put("source", CwService.source);
                o.put("word", CwService.word); o.put("words", CwService.words); o.put("error", CwService.error);
                o.put("sent", new org.json.JSONArray(java.util.Arrays.asList(CwService.sent)));
                o.put("id", "" + CwService.storyId); o.put("refreshing", Refresher.busy());
                long at = prefs.getLong("sleepAt", 0);
                o.put("sleepLeft", at > 0 ? (int) Math.max(1, (at - System.currentTimeMillis() + 59999) / 60000) : 0);
                o.put("news", db.counts(Refresher.notBefore(prefs), online()));
                o.put("stopWhy", prefs.getString("stopWhy", "")); o.put("stopAt", prefs.getLong("stopAt", 0)); o.put("stopKill", prefs.getBoolean("stopKill", false)); o.put("battery", batteryFree());
                return o.toString();
            } catch (Exception e) { return "{\"status\":\"stopped\",\"error\":\"" + e.getClass().getSimpleName() + "\",\"news\":{\"state\":\"has_news\"}}"; }
        }
        @JavascriptInterface public String band() {
            Band b = CwService.band;
            // passLo and passHi are the receiver's passband in Hz around the frequency it listens on.
            int tone = prefs.getInt("pitch", 600);
            double[] e = Rx.edgesBw(CwService.bw(prefs), tone, 0), heard = {e[0] - tone, e[1] - tone};
            return "{\"on\":" + (b != null) + ",\"dial\":" + String.format(java.util.Locale.ROOT, "%.2f", CwService.dial) + ",\"rit\":" + CwService.rit
                + ",\"passLo\":" + Math.round(heard[0]) + ",\"passHi\":" + Math.round(heard[1])
                + ",\"low\":" + hfNow().lo + ",\"high\":" + hfNow().hi + ",\"news\":" + Band.NEWS + ",\"hf\":" + hfNow().id
                + ",\"bands\":" + (b == null ? "[]" : b.bandsJson())
                + ",\"sky\":\"" + (b == null ? "" : b.sky()) + "\""
                + ",\"contest\":\"" + (b == null || b.contest() == null ? "" : b.contest()) + "\""
                + ",\"act\":" + (b == null ? "[]" : b.activityJson())
                + ",\"story\":" + (b == null ? "{\"on\":false}" : b.storyJson())
                + ",\"wx\":" + (b == null ? "{\"on\":false}" : b.wxJson())
                + ",\"events\":" + (b == null ? "{}" : b.eventsJson())
                + ",\"plan\":" + (b == null ? "null" : b.planJson())
                + ",\"elm\":" + (b == null ? "{\"on\":false}" : b.elmerJson()) + "}";
        }
        /** The regions the listener can be in, as a JSON list of names; the region setting is an index into it. */
        @JavascriptInterface public String regions() { return new org.json.JSONArray(java.util.Arrays.asList(Prop.REGION_NAME)).toString(); }
        /** For the waterfall and the S-meter, read many times a second: {"s": meter, "n": bulletin keyed share, "w": stations}. */
        @JavascriptInterface public String panel() {
            Band b = CwService.band;
            int all = CwService.newsAll.getAndSet(0), on = CwService.newsOn.getAndSet(0);
            int tAll = CwService.txAll.getAndSet(0), tOn = CwService.txOn.getAndSet(0);
            Keyer k = keyer;
            // Your own signal: the share of the time your key was down, at your transmit frequency (the dial, or the split one).
            double tx = tAll == 0 ? 0 : Math.min(1, tOn / (double) tAll);
            if (k != null && k.keyDown) tx = Math.max(tx, 0.5);
            return String.format(java.util.Locale.ROOT, "{\"s\":%.4f,\"n\":%.2f,\"t\":[%.3f,%.2f],\"w\":", CwService.meter, all == 0 ? 0 : Math.min(1, on / (double) all), CwService.txKhz(), tx) + (b == null ? "[]" : b.waterfallJson()) + "}";
        }
        @JavascriptInterface public void setRit(int hz) {
            int v = Math.max(-500, Math.min(500, hz));
            CwService.rit = v;
            CwService.lastUserTune = System.currentTimeMillis();
            prefs.edit().putInt("rit", v).apply();
        }
        /** The thumbwheel: the filter's width in Hz, at once (no settings round), and kept. */
        @JavascriptInterface public void setBw(int hz) {
            int b = Math.max(Rx.MIN_BW, Math.min(Rx.MAX_BW, hz));
            Engine e = CwService.engine;
            if (e != null) e.bwHz = b;
            prefs.edit().putInt("bw", b).apply();
        }
        /**
         * The news from the Listen tab: the receiver goes to the bulletin on 40 m and stays there. Going to the strongest
         * signal after a contact is switched off (its delay is kept for the Follow button on the Band tab).
         */
        @JavascriptInterface public void newsHere() {
            Band b = CwService.band;
            if (b != null && b.hasLive()) return;
            SharedPreferences.Editor ed = prefs.edit();
            int f = prefs.getInt("follow", 0);
            if (f > 0) ed.putInt("followWas", f);
            ed.putInt("follow", 0).apply();
            CwService.follow = 0;
            setDial(Band.NEWS - CwService.rit / 1000.0);
            CwService.lastUserTune = System.currentTimeMillis();
        }
        /** The band the receiver is on. */
        private Hf hfNow() { Band b = CwService.band; return b != null ? b.hf() : Hf.of(prefs.getInt("hf", Hf.M40)); }
        /** Moves the receiver to band id, keeping where it was on the band it leaves; false while a contact is on. */
        private boolean switchBand(int id) {
            Band b = CwService.band;
            Hf from = hfNow();
            if (b != null && !b.setHf(id)) return false;
            prefs.edit().putFloat("dial" + from.id, (float) CwService.dial).putInt("hf", id).apply();
            return true;
        }
        /** A light click in the fingers, for the tuning knob. */
        @JavascriptInterface public void tick() { runOnUiThread(() -> web.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)); }
        @JavascriptInterface public String bandCopy() { Band b = CwService.band; return b == null ? "" : b.copy(CwService.rxKhz()); }
        @JavascriptInterface public void setDial(double khz) {
            if (Double.isNaN(khz)) return;
            // A frequency on another band takes the receiver there (the skeds, the weather station and the net are on 40 m).
            Hf to = Hf.at(khz), now = hfNow();
            if (to != null && to != now) { if (!switchBand(to.id)) return; now = to; }
            double d = Math.max(now.lo, Math.min(now.hi, khz));
            CwService.dial = d;
            CwService.lastUserTune = System.currentTimeMillis();
            prefs.edit().putFloat("dial", (float) d).apply();
        }
        /** Puts the receiver on band id (an Hf id) where it was last tuned there; returns the dial, or NaN while a contact is on. */
        @JavascriptInterface public double setHf(int id) {
            Hf to = Hf.of(id);
            if (to == hfNow()) return CwService.dial;
            if (!switchBand(to.id)) return Double.NaN;
            double d = prefs.getFloat("dial" + to.id, (float) to.start);
            if (d < to.lo || d > to.hi) d = to.start;
            CwService.dial = d;
            CwService.split = Double.NaN;
            CwService.lastUserTune = System.currentTimeMillis();
            prefs.edit().putFloat("dial", (float) d).apply();
            return d;
        }
        @JavascriptInterface public double nextSignal(int dir) {
            Band b = CwService.band;
            // Lands the receiver on the station, so with RIT on the dial ends up beside it.
            double d = (b == null ? CwService.rxKhz() : b.next(CwService.rxKhz(), dir)) - CwService.rit / 1000.0;
            setDial(d);
            return CwService.dial;
        }
        @JavascriptInterface public String abbrevs() { return Abbrev.json(); }
        @JavascriptInterface public String settings() {
            try {
                JSONObject o = new JSONObject();
                o.put("wpm", prefs.getInt("wpm", 20)); o.put("eff", prefs.getInt("eff", 12)); o.put("pitch", prefs.getInt("pitch", 600));
                o.put("volume", prefs.getInt("volume", 80)); o.put("mode", prefs.getInt("mode", TextNorm.HEADLINE)); o.put("abbr", prefs.getInt("abbr", Abbrev.LIGHT)); o.put("band", prefs.getInt("band", 1)); o.put("activity", prefs.getInt("activity", 1));
                o.put("bed", prefs.getInt("bed", Bed.BAND)); o.put("bedDb", Math.max(-54, Math.min(-26, prefs.getInt("bedDb", -40))));
                o.put("filter", prefs.getInt("filter", Rx.WIDE)); o.put("bw", CwService.bw(prefs)); o.put("followWas", prefs.getInt("followWas", 2)); o.put("agc", prefs.getInt("agc", 1)); o.put("side", prefs.getInt("side", 0)); o.put("shift", prefs.getInt("shift", 0)); o.put("apf", prefs.getInt("apf", 0)); o.put("nb", prefs.getInt("nb", 0)); o.put("weather", prefs.getInt("weather", 0)); o.put("weather2", prefs.getInt("weather2", Sky.STATIC)); o.put("realwx", prefs.getInt("realwx", 0)); o.put("span", prefs.getInt("span", 40)); o.put("zoom", prefs.getInt("zoom", 0)); o.put("region", prefs.getInt("region", 0));
                o.put("auto", prefs.getBoolean("auto", true) ? 1 : 0); o.put("announce", prefs.getBoolean("announce", true) ? 1 : 0);
                o.put("follow", prefs.getInt("follow", 0)); o.put("sleep", prefs.getInt("sleep", 0));
                o.put("age", prefs.getInt("age", 0)); o.put("refresh", prefs.getInt("refresh", 30));
                Profile d = Profile.defaults();
                o.put("mycall", prefs.getString("mycall", d.call)); o.put("myname", prefs.getString("myname", d.name)); o.put("myqth", prefs.getString("myqth", d.qth));
                o.put("myrig", prefs.getString("myrig", d.rig)); o.put("myant", prefs.getString("myant", d.ant));
                o.put("power", prefs.getInt("power", d.power)); o.put("sendwpm", prefs.getInt("sendwpm", d.sendWpm)); o.put("manners", prefs.getInt("manners", d.manners)); o.put("sendwith", prefs.getInt("sendwith", d.sendWith));
                o.put("kmode", prefs.getInt("kmode", Paddle.IAMBIC_B)); o.put("kswap", prefs.getInt("kswap", 0)); o.put("kvib", prefs.getInt("kvib", 1));
                o.put("relay", prefs.getInt("relay", 0)); o.put("manmade", prefs.getInt("manmade", Radar.SOMETIMES)); o.put("lessons", prefs.getInt("lessons", 0)); o.put("binaural", prefs.getInt("binaural", 0));
                Elmer el = CwService.elmer(prefs);
                Elmer.Memory em = elmerMemory();
                o.put("skeds", em.done); o.put("skedStars", em.clean); o.put("skedNext", em.next()); o.put("skedNextWords", em.nextWords()); o.put("elmer", el.call); o.put("elmerName", el.name);
                o.put("meaning", prefs.getInt("meaning", 0)); o.put("slowCorner", prefs.getInt("slowCorner", 1));
                o.put("story", prefs.getString("story", ""));
                o.put("wxreal", prefs.getInt("wxreal", 0)); o.put("wxplace", WxFetch.hasPlace(prefs) ? prefs.getString("wxshown", prefs.getString("wxplace", "")) : ""); o.put("wxstatus", WxFetch.status(prefs));
                o.put("hint", prefs.getInt("hint", 1)); o.put("showtext", prefs.getInt("showtext", 0)); o.put("ckind", prefs.getInt("ckind", Partner.STANDARD));
                return o.toString();
            } catch (Exception e) { return "{}"; }
        }
        @JavascriptInterface public void stopSeen() { prefs.edit().remove("stopWhy").apply(); }
        /** Asks Android to let the app run in the background without its battery limits. */
        @JavascriptInterface public void batteryAsk() {
            runOnUiThread(() -> {
                try { startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName()))); }
                catch (RuntimeException e) {
                    try { startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); } catch (RuntimeException ignored) { }
                }
            });
        }
        @JavascriptInterface public void set(String key, int value) {
            SharedPreferences.Editor e = prefs.edit();
            if (key.equals("auto") || key.equals("announce")) e.putBoolean(key, value != 0); else e.putInt(key, value);
            if (key.equals("wpm") && prefs.getInt("eff", 12) > value) e.putInt("eff", value);
            if (key.equals("eff")) e.putInt("eff", Math.min(value, prefs.getInt("wpm", 20)));
            if (key.equals("sleep")) e.putLong("sleepAt", value > 0 ? System.currentTimeMillis() + value * 60000L : 0);
            e.commit();
            if (key.equals("refresh")) RefreshJob.schedule(MainActivity.this, value);
            if (key.equals("wxreal") && value == 1) wxFetchNow();
            if (keyer != null && keyer.running()) keyer.apply();
            if (!CwService.status.equals(CwService.STOPPED)) service(CwService.APPLY, -1);
        }
        // ---- the weather station ----

        /**
         * Finds the place for the weather station: a typed position such as "52.2, 21.0" as it is, or a town name
         * looked up once at Open-Meteo. The answer comes to the page as onWxFound({place, status} or {error}).
         */
        @JavascriptInterface public void wxFind(String text) {
            String q = text == null ? "" : text.trim();
            if (q.isEmpty()) { wxFound("{\"error\":\"Type a town, or a position such as 52.2, 21.0\"}"); return; }
            new Thread(() -> {
                try {
                    WxStation.Place pl = WxFetch.find(q);
                    if (pl == null) { wxFound("{\"error\":" + JSONObject.quote("No place called " + q + " was found.") + "}"); return; }
                    String shown = pl.country.isEmpty() ? pl.name : pl.name + ", " + pl.country;
                    prefs.edit().putFloat("wxlat", (float) pl.lat).putFloat("wxlon", (float) pl.lon).putString("wxplace", pl.name).putString("wxshown", shown)
                        .remove("wxjson").putLong("wxat", 0).putLong("wxtry", 0).putString("wxerr", "").commit();
                    if (!CwService.status.equals(CwService.STOPPED)) service(CwService.APPLY, -1);
                    wxFound("{\"place\":" + JSONObject.quote(shown) + ",\"status\":" + JSONObject.quote(WxFetch.status(prefs)) + "}");
                    if (WxFetch.weather(prefs, true)) wxApplied();
                    else wxFound("{\"status\":" + JSONObject.quote(WxFetch.status(prefs)) + "}");
                } catch (java.io.IOException e) {
                    wxFound("{\"error\":" + JSONObject.quote("The place lookup failed: " + e.getMessage()) + "}");
                } catch (RuntimeException e) {
                    wxFound("{\"error\":" + JSONObject.quote("The place lookup failed: " + e) + "}");
                }
            }, "wx-find").start();
        }
        /** What the weather station sends now, for Settings. */
        @JavascriptInterface public String wxStatus() { return WxFetch.status(prefs); }

        /** Stores one text of "Your station". Returns "" when accepted, otherwise a message for the page and nothing is stored. */
        @JavascriptInterface public String setText(String key, String value) {
            if (!(key.equals("mycall") || key.equals("myname") || key.equals("myqth") || key.equals("myrig") || key.equals("myant"))) return "Unknown setting";
            String v = Profile.clean(key, value), msg = Profile.check(key, v);
            if (!msg.isEmpty()) return msg;
            prefs.edit().putString(key, v).commit();
            if (!CwService.status.equals(CwService.STOPPED)) service(CwService.APPLY, -1);
            return "";
        }

        // ---- the story station ----

        /** The stories that can be played, shipped ones first: [{"id","title","added","total","episodes":[{"t","first"}]}]. */
        @JavascriptInterface public String stories() { try { return Stories.listJson(MainActivity.this); } catch (Exception e) { return "[]"; } }
        /** Chooses the story on 7010 kHz ("" for none). It resumes where it was last heard. Returns "" or a message. */
        @JavascriptInterface public String chooseStory(String id) {
            String v = id == null ? "" : id;
            if (!v.isEmpty() && !Stories.exists(MainActivity.this, v)) return "That story is not there any more.";
            prefs.edit().putString("story", v).commit();
            if (!CwService.status.equals(CwService.STOPPED)) service(CwService.APPLY, -1);
            return "";
        }
        /** Opens the system file picker for a .txt story; the result comes to the page as onStoryPicked({id, title} or {error}). */
        @JavascriptInterface public void pickStory() {
            runOnUiThread(() -> {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                    .putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"text/plain", "application/epub+zip", "text/*", "application/octet-stream"});
                try { startActivityForResult(i, PICK_STORY); }
                catch (RuntimeException e) { storyPicked("{\"error\":\"No file picker on this phone.\"}"); }
            });
        }
        /**
         * Looks for books: src Library.GUTENBERG (on its site) or Library.WOLNE (in its catalogue, fetched once a month).
         * The answer comes to the page as onBooks({"src","q","hits":[{"src","id","title","author"}]} or {"src","q","error"}).
         */
        @JavascriptInterface public void bookSearch(String src, String q) {
            final String query = q == null ? "" : q.trim(), from = Library.WOLNE.equals(src) ? Library.WOLNE : Library.GUTENBERG;
            if (query.isEmpty()) return;
            new Thread(() -> {
                String head = "\"src\":" + Script.quote(from) + ",\"q\":" + Script.quote(query);
                String r;
                if (from.equals(Library.WOLNE)) {
                    String cat = Stories.wlCatalogue(MainActivity.this);
                    r = cat == null ? "{" + head + ",\"error\":\"Wolne Lektury cannot be reached. Check the internet connection.\"}"
                        : "{" + head + ",\"hits\":" + Library.json(Library.wlSearch(cat, query, 30)) + "}";
                } else {
                    byte[] b = Stories.fetch(Library.gutenbergSearch(query), 2 * 1024 * 1024);
                    r = b == null ? "{" + head + ",\"error\":\"Project Gutenberg cannot be reached. Check the internet connection.\"}"
                        : "{" + head + ",\"hits\":" + Library.json(Library.gutenberg(new String(b, java.nio.charset.StandardCharsets.UTF_8))) + "}";
                }
                final String js = r;
                runOnUiThread(() -> web.evaluateJavascript("window.onBooks&&onBooks(" + js + ")", null));
            }).start();
        }
        /** Downloads a book found by bookSearch, adds it and makes it the story on 7010; the page hears onStoryPicked. */
        @JavascriptInterface public void bookGet(String src, String id, String title, String author) {
            final String url = Library.textUrl(src, id);
            if (url == null) { storyPicked("{\"error\":\"That book cannot be fetched.\"}"); return; }
            final Library.Hit h = new Library.Hit(src, id, title == null ? id : title, author == null ? "" : author);
            new Thread(() -> {
                byte[] b = Stories.fetch(url, Stories.MAX_BYTES + 1);
                String r = b == null ? "{\"error\":\"The book could not be downloaded.\"}" : b.length > Stories.MAX_BYTES ? "{\"error\":\"The book is longer than 5 MB of text.\"}" : Stories.addBytes(MainActivity.this, Library.fileName(h), b);
                try {
                    String nid = new JSONObject(r).optString("id", "");
                    if (!nid.isEmpty()) {
                        prefs.edit().putString("story", nid).commit();
                        if (!CwService.status.equals(CwService.STOPPED)) service(CwService.APPLY, -1);
                    }
                } catch (Exception ignored) { }
                storyPicked(r);
            }).start();
        }
        /** Removes an added story; the shipped ones stay. Returns "" or a message. */
        @JavascriptInterface public String removeStory(String id) {
            if (id == null || !id.startsWith("file:")) return "Only added files can be removed.";
            boolean chosen = id.equals(prefs.getString("story", ""));
            SharedPreferences.Editor e = prefs.edit().remove(Stories.lineKey(id));
            if (chosen) e.putString("story", "");
            e.commit();
            if (chosen && !CwService.status.equals(CwService.STOPPED)) service(CwService.APPLY, -1);
            return Stories.remove(MainActivity.this, id) ? "" : "The file could not be removed.";
        }
        /** Goes to an over of the story (Episode menu, Position slider, Again) and keeps that position at once. */
        @JavascriptInterface public void storyFrom(int line) {
            Band b = CwService.band;
            String on = CwService.storyOn;
            if (b != null && !on.isEmpty()) {
                b.setStoryLine(line);
                prefs.edit().putInt(Stories.lineKey(on), b.storyLine()).apply();
            } else {
                String id = prefs.getString("story", "");
                if (!id.isEmpty()) prefs.edit().putInt(Stories.lineKey(id), Math.max(0, line)).apply();
            }
        }

        // ---- a live contact with a station on the band ----

        @JavascriptInterface public String liveState() {
            try {
                Band b = CwService.band;
                JSONObject o = new JSONObject(b == null ? "{\"on\":false}" : b.liveJson());
                boolean on = o.optBoolean("on");
                if (!on) finishContact();
                boolean elmerCq = b != null && CwService.engine != null && !on && b.elmerCalling(CwService.rxKhz());
                o.put("canAnswer", elmerCq || b != null && CwService.engine != null && !on && b.cqNear(CwService.rxKhz()) != null);
                o.put("elmerCq", elmerCq);
                o.put("canCall", b != null && CwService.engine != null && !on && b.clearAt(CwService.dial));
                o.put("canCheckIn", b != null && CwService.engine != null && !on && b.canCheckIn(CwService.rxKhz()));
                o.put("canCallDx", b != null && CwService.engine != null && !on && b.dxNear(CwService.rxKhz()) != null);
                o.put("tx", CwService.txKhz());
                o.put("splitOn", !Double.isNaN(CwService.split));
                // Copy practice is offered only between contacts.
                if (!on && b != null) o.put("copy", new JSONObject("{\"c\":" + b.copyJson() + "}").opt("c"));
                synchronized (liveLock) {
                    o.put("summary", on ? "" : summary);
                    if (!on && (skedAfter > 0 || wordsAfter > 0) && !summary.isEmpty()) {
                        Elmer.Memory m = elmerMemory();
                        int nx = m.next(), nw = m.nextWords();
                        o.put("skedAfter", skedAfter); o.put("wordsAfter", wordsAfter);
                        o.put("skedNext", nx); o.put("skedNextTitle", Elmer.TITLE[nx - 1]);
                        o.put("skedNextWords", nw); if (nw > 0) o.put("skedNextWordsTitle", Elmer.PIECES[nw - 1].title);
                    }
                    if (on && contact instanceof Pileup) logPile(((Pileup) contact).takeLogged(false), System.currentTimeMillis());
                }
                return o.toString();
            } catch (Exception e) { return "{\"on\":false}"; }
        }
        /** Answers the CQ station in the filter. Returns "" or a message for the page. */
        @JavascriptInterface public String answer() {
            Band b = CwService.band;
            if (b == null || CwService.engine == null) return "Press play to start the band.";
            double khz = CwService.rxKhz();
            if (b.elmerCalling(khz)) {
                Elmer.Memory m = elmerMemory();
                int w = m.nextWords();
                return w > 0 ? startWords(b, w, true) : startSked(b, m.next(), true);
            }
            Qso q = b.cqNear(khz);
            if (q == null) return "No station is calling CQ here.";
            Profile me = profile();
            Regulars regs = CwService.regulars;
            int reg = regs == null ? -1 : regs.index(q.call[0]);
            Partner p = reg < 0 ? Partner.from(q, 0, b.scene(), new Dsp.Rng(System.nanoTime()), me, me.manners)
                : Partner.from(q, 0, b.scene(), new Dsp.Rng(System.nanoTime()), me, me.manners, regs.ops[reg], regs.memory(reg));
            p.baseWpm = prefs.getInt("wpm", 20); p.logged = db.logCount();
            if (!b.takeOver(khz, p)) return "That station cannot be answered now.";
            synchronized (liveLock) { contact = p; contactKhz = khz; summary = ""; }
            return "";
        }
        /** Calls CQ on the dial: the contact opens, the user sends the CQ, and a station answers after it. */
        @JavascriptInterface public String callCq() {
            Band b = CwService.band;
            Engine e = CwService.engine;
            if (b == null || e == null) return "Press play to start the band.";
            if (!b.clearAt(CwService.dial)) return "Another station is on this frequency. Tune to a clear one.";
            Profile me = profile();
            // Now and then one of the regulars on the air answers, and greets the user by name if they have met.
            Dsp.Rng rr = new Dsp.Rng(System.nanoTime());
            Regulars regs = CwService.regulars;
            int reg = regs != null && rr.chance(0.35) ? b.freeRegular(rr) : -1;
            int kind = Math.max(0, Math.min(2, prefs.getInt("ckind", Partner.STANDARD)));
            Partner p = reg < 0 ? Partner.answering(rr, b.scene(), me, me.manners, kind) : Partner.answering(rr, b.scene(), me, me.manners, kind, regs.ops[reg], regs.memory(reg));
            p.baseWpm = prefs.getInt("wpm", 20); p.logged = db.logCount();
            // The user sends the CQ themselves; a station answers once it has heard it.
            p.waitForCq();
            if (!b.answerMe(CwService.dial, p, 0)) return "A contact is already running.";
            synchronized (liveLock) { contact = p; contactKhz = CwService.dial; summary = ""; }
            return "";
        }
        /** Joins the QRS net the receiver is tuned to: the user's overs go to the net control from now on. */
        @JavascriptInterface public String checkIn() {
            Band b = CwService.band;
            if (b == null || CwService.engine == null) return "Press play to start the band.";
            double khz = CwService.rxKhz();
            Net n = b.joinNet(khz, profile());
            if (n == null) return "The net is not taking check-ins now.";
            synchronized (liveLock) { contact = n; contactKhz = Net.KHZ; summary = ""; }
            return "";
        }
        /**
         * Your own pile-up: you call CQ on the dial as a park (0) or summit (1) activator or a rare call (2), and stations
         * call you, some on top of each other. You pick them out one by one, until you send QRT.
         */
        @JavascriptInterface public String pileup(int kind) {
            Band b = CwService.band;
            Engine e = CwService.engine;
            if (b == null || e == null) return "Press play to start the band.";
            if (b.hasLive()) return "A contact is already running.";
            if (!b.clearAt(CwService.dial)) return "Another station is on this frequency. Tune to a clear one.";
            Profile me = profile();
            double khz = CwService.dial;
            Pileup p = new Pileup(new Dsp.Rng(System.nanoTime()), b.scene(), me, Math.max(0, Math.min(2, kind)), khz);
            // The callers come after the user's own CQ.
            if (!b.startPileup(p, -1)) return "A contact is already running.";
            synchronized (liveLock) { contact = p; contactKhz = khz; summary = ""; }
            return "";
        }
        /**
         * The emergency net exercise (Emcomm.FLOOD to RELIEF): the receiver goes to its net on 40 m and net control opens.
         * Returns "" or a message.
         */
        @JavascriptInterface public String emcomm(int kind) {
            Band b = CwService.band;
            if (b == null || CwService.engine == null) return "Press play to start the band.";
            if (b.hasLive()) return "A contact is already running.";
            setDial(Emcomm.KHZ - CwService.rit / 1000.0);
            if (b.hf().id != Hf.M40) return "Could not move to 40 m. Try again.";
            java.util.Calendar u = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"));
            Emcomm em = new Emcomm(new Dsp.Rng(System.nanoTime()), b.scene(), profile(), Math.max(0, Math.min(Emcomm.COUNT - 1, kind)),
                u.get(java.util.Calendar.HOUR_OF_DAY), u.get(java.util.Calendar.MINUTE), u.get(java.util.Calendar.MONTH), u.get(java.util.Calendar.DAY_OF_MONTH));
            if (!b.startEmcomm(Emcomm.KHZ, em)) return "A contact is already running.";
            synchronized (liveLock) { contact = em; contactKhz = Emcomm.KHZ; summary = ""; lessonKind = -1; }
            return "";
        }
        /** The exercise's scenarios for the page: [{"k","t","about","place"}]. */
        @JavascriptInterface public String emcommList() {
            StringBuilder o = new StringBuilder("[");
            for (int k = 0; k < Emcomm.COUNT; k++) {
                if (k > 0) o.append(',');
                o.append("{\"k\":").append(k).append(",\"t\":").append(Script.quote(Emcomm.title(k))).append(",\"about\":").append(Script.quote(Emcomm.blurb(k))).append('}');
            }
            return o.append(']').toString();
        }
        /**
         * Lessons on the air, 0 to 6 (Lesson.TITLE). The contact lessons are a patient partner who calls you on the dial
         * (a standard contact, then a chatty one); the others are the lesson station there.
         */
        @JavascriptInterface public String lesson(int kind) {
            Band b = CwService.band;
            if (b == null || CwService.engine == null) return "Press play to start the band.";
            if (b.hasLive()) return "A contact is already running.";
            if (!b.clearAt(CwService.dial)) return "Another station is on this frequency. Tune to a clear one.";
            kind = Math.max(0, Math.min(Lesson.COUNT - 1, kind));
            Profile me = profile();
            Dsp.Rng rr = new Dsp.Rng(System.nanoTime());
            Live l;
            if (Lesson.onAir(kind)) {
                Lesson ls = new Lesson(rr, b.scene(), me, kind);
                if (!b.startLesson(CwService.dial, ls)) return "A contact is already running.";
                l = ls;
            } else {
                Partner p = Partner.answering(rr, b.scene(), me, Profile.PATIENT, kind == Lesson.CONTACT ? Partner.STANDARD : Partner.CHATTY);
                p.baseWpm = prefs.getInt("wpm", 20); p.logged = db.logCount();
                if (!b.answerMe(CwService.dial, p, 1.5)) return "A contact is already running.";
                l = p;
            }
            synchronized (liveLock) { contact = l; contactKhz = CwService.dial; summary = ""; lessonKind = kind; }
            return "";
        }
        /**
         * Step n (1 to 18, Elmer.TITLE) with the Elmer: the receiver goes to 7028 and the step begins there. The last is a
         * stranger who calls you on a clear frequency away from him.
         */
        @JavascriptInterface public String sked(int n) {
            Band b = CwService.band;
            if (b == null || CwService.engine == null) return "Press play to start the band.";
            if (b.hasLive()) return "A contact is already running.";
            return startSked(b, Elmer.clamp(n), false);
        }
        /** Makes a step (1 to 18) or a lesson of words (100 + p) the next thing, back or forward; what was done stays done. */
        @JavascriptInterface public String skedGo(int item) {
            if (!Elmer.validItem(item)) return "";
            Elmer.Memory m = elmerMemory();
            m.cursor = item;
            saveElmer(m);
            return "";
        }
        /** Lesson of words p (1 to Elmer.PIECES.length) with the Elmer on 7028: the receiver goes there and he begins. */
        @JavascriptInterface public String learn(int p) {
            Band b = CwService.band;
            if (b == null || CwService.engine == null) return "Press play to start the band.";
            if (b.hasLive()) return "A contact is already running.";
            return startWords(b, Elmer.clampPiece(p), false);
        }
        /**
         * The Elmer's steps for the Skeds list: {"elmer","name","next","nextWords","units":[{"t","steps":[{"n","t","a",
         * "done","star","lines":[what you will send],"demo":whether it can be heard first,"words":[the lessons of words
         * before it: {"p","t","done","lines":[[what you send, what it means]]}]}]}]}.
         */
        @JavascriptInterface public String skedList() {
            try {
                Elmer el = CwService.elmer(prefs);
                Elmer.Memory m = elmerMemory();
                Profile me = profile();
                JSONObject o = new JSONObject();
                o.put("elmer", el.call); o.put("name", el.name); o.put("next", m.next()); o.put("nextWords", m.nextWords());
                org.json.JSONArray us = new org.json.JSONArray();
                for (int u = 0; u < Elmer.UNIT.length; u++) {
                    JSONObject uo = new JSONObject();
                    uo.put("t", Elmer.UNIT[u]);
                    org.json.JSONArray st = new org.json.JSONArray();
                    for (int n = Elmer.UNIT_FROM[u]; n < Elmer.UNIT_FROM[u + 1]; n++) {
                        JSONObject so = new JSONObject();
                        so.put("n", n); so.put("t", Elmer.TITLE[n - 1]); so.put("a", Elmer.ABOUT[n - 1]);
                        so.put("done", m.finished(n)); so.put("star", m.star(n)); so.put("demo", Elmer.demoable(n));
                        so.put("lines", new org.json.JSONArray(el.lines(me, n)));
                        org.json.JSONArray ws = new org.json.JSONArray();
                        for (int p : Elmer.piecesBefore(n)) {
                            JSONObject wo = new JSONObject();
                            wo.put("p", p); wo.put("t", Elmer.PIECES[p - 1].title); wo.put("done", m.wfinished(p));
                            org.json.JSONArray wl = new org.json.JSONArray();
                            for (String[] x : Elmer.pieceLines(p, me, el)) wl.put(new org.json.JSONArray().put(x[0]).put(x[1]));
                            wo.put("lines", wl);
                            ws.put(wo);
                        }
                        so.put("words", ws);
                        st.put(so);
                    }
                    uo.put("steps", st);
                    us.put(uo);
                }
                o.put("units", us);
                return o.toString();
            } catch (Exception e) { return "{\"units\":[]}"; }
        }
        /** He works a visitor on 7028 in a QSO that shows step n, and the receiver goes there. Returns "" or a message for the page. */
        @JavascriptInterface public String skedDemo(int n) {
            Band b = CwService.band;
            if (b == null || CwService.engine == null) return "Press play to start the band.";
            if (b.hasLive()) return "A contact is already running.";
            if (b.elmer() == null) return "The Elmer is not on the band. Press play again.";
            if (b.hf().id != Hf.M40) setDial(Elmer.KHZ - CwService.rit / 1000.0);
            if (b.elmerDemo(Elmer.clamp(n)) == null) return "He is busy for a moment. Try again in a minute.";
            setDial(Elmer.KHZ - CwService.rit / 1000.0);
            return "";
        }
        /** Starts lesson of words p: as an answer to his CQ (viaCq) or at once, on 7028. Returns "" or a message for the page. */
        private String startWords(Band b, int p, boolean viaCq) {
            Elmer el = b.elmer();
            if (el == null) return "The Elmer is not on the band. Press play again.";
            if (!viaCq || b.hf().id != Hf.M40) setDial(Elmer.KHZ - CwService.rit / 1000.0);
            Elmer.Practice w = new Elmer.Practice(el, elmerMemory(), profile(), p, viaCq, b.scene());
            List<Qso.Op> ops = new ArrayList<>();
            ops.add(el.op);
            if (!b.elmerStart(w, ops)) return "A contact is already running.";
            synchronized (liveLock) { contact = w; contactKhz = Elmer.KHZ; summary = ""; lessonKind = -1; skedStranger = false; }
            return "";
        }
        /** Starts sked n: as an answer to his CQ (viaCq) or as the sked he calls you for. Returns "" or a message for the page. */
        private String startSked(Band b, int n, boolean viaCq) {
            Elmer el = b.elmer();
            if (el == null) return "The Elmer is not on the band. Press play again.";
            Profile me = profile();
            Dsp.Rng rr = new Dsp.Rng(System.nanoTime());
            Elmer.Memory m = elmerMemory();
            if (b.hf().id != Hf.M40) setDial(Elmer.KHZ - CwService.rit / 1000.0);
            if (n == Elmer.STRANGER && !viaCq) {
                double f = b.quietSpot(Elmer.KHZ + 2);
                if (Double.isNaN(f)) return "The band is too busy for a stranger to call you now. Try again in a minute.";
                setDial(f);
                Partner p = Partner.answering(rr, b.scene(), me, Profile.PATIENT, Partner.CHATTY);
                p.baseWpm = prefs.getInt("wpm", 20); p.logged = db.logCount();
                if (!b.answerMe(f, p, 2.0)) return "A contact is already running.";
                synchronized (liveLock) { contact = p; contactKhz = f; summary = ""; lessonKind = -1; skedStranger = true; }
                return "";
            }
            if (!viaCq) setDial(Elmer.KHZ - CwService.rit / 1000.0);
            Live l;
            List<Qso.Op> ops = new ArrayList<>();
            if (n == Elmer.RELAY) {
                Lesson ls = new Lesson(rr, b.scene(), me, Lesson.RELAY, el);
                ops.addAll(ls.ops);
                l = ls;
            } else {
                // Answering his CQ when the stranger is next, or when every step is done, is a friendly chat (the Sked makes it so).
                l = new Elmer.Sked(el, m, me, n, viaCq, rr, b.scene());
                ops.add(el.op);
            }
            if (!b.elmerStart(l, ops)) return "A contact is already running.";
            synchronized (liveLock) { contact = l; contactKhz = Elmer.KHZ; summary = ""; lessonKind = -1; skedStranger = false; }
            return "";
        }
        /** Starts calling the DX station that works split, tuned to it or to its callers. */
        @JavascriptInterface public String callDx() {
            Band b = CwService.band;
            if (b == null || CwService.engine == null) return "Press play to start the band.";
            Dx d = b.joinDx(CwService.rxKhz(), profile());
            if (d == null) return "The DX is not on the air now.";
            synchronized (liveLock) { contact = d; contactKhz = d.baseKhz(); summary = ""; }
            return "";
        }
        /** Split: from now on you transmit where the receiver is tuned now, wherever you tune afterwards. */
        @JavascriptInterface public void txHere() { CwService.split = CwService.rxKhz(); }
        /** Split off: you transmit on the dial again. */
        @JavascriptInterface public void txOff() { CwService.split = Double.NaN; }
        /** Plays what the user typed and gives it to the partner as an over. */
        @JavascriptInterface public String sendText(String text) {
            Band b = CwService.band;
            Engine e = CwService.engine;
            Live p = b == null ? null : b.livePartner();
            if (p == null || e == null) return "No contact is running.";
            String t = text == null ? "" : text.toUpperCase().replaceAll("\\s+", " ").trim();
            if (t.isEmpty()) return "Type something to send.";
            Profile me = profile();
            Keying k = Keying.build(t, new Timing(me.sendWpm, me.sendWpm), CwService.RATE);
            double secs = k.totalSamples / (double) CwService.RATE;
            e.send(k);
            b.userOver(Heard.parse(t, p.expect()), secs, me.sendWpm, CwService.txKhz(), secs);
            return "";
        }
        /** Puts the dial on the live station and clears RIT. */
        @JavascriptInterface public void net() {
            Band b = CwService.band;
            double d = b == null ? Double.NaN : b.liveKhz();
            if (Double.isNaN(d)) return;
            CwService.dial = d; CwService.rit = 0; CwService.lastUserTune = System.currentTimeMillis();
            prefs.edit().putFloat("dial", (float) d).putInt("rit", 0).apply();
        }
        @JavascriptInterface public void endContact() {
            Band b = CwService.band;
            finishContact();
            if (b != null) b.endLive();
        }

        // ---- the paddle on the screen ----

        /** The page says whether the paddle is wanted (Band tab visible, a contact open, "Paddle" chosen). */
        @JavascriptInterface public void paddleOn(boolean on) { if (on) keyer().start(); else if (keyer != null) keyer.stop(); }
        /** A paddle goes down or up: left (dits, unless swapped) or right. */
        @JavascriptInterface public void paddle(boolean left, boolean down) { Keyer k = keyer; if (k != null) k.press(left, down); }
        /** What the paddle has sent so far in this over, the last over, and whether the key is down. */
        @JavascriptInterface public String paddleState() {
            try {
                Keyer k = keyer;
                JSONObject o = new JSONObject();
                o.put("running", k != null && k.running());
                o.put("heard", k == null ? "" : k.heard); o.put("sent", k == null ? "" : k.sent);
                o.put("key", k != null && k.keyDown); o.put("ms", k == null ? 0 : k.latencyMs);
                return o.toString();
            } catch (Exception e) { return "{}"; }
        }

        // ---- the key through the microphone ----

        /** Asks for the microphone permission if it is not yet granted. Returns true when it is granted now. */
        @JavascriptInterface public boolean micPermission() {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) return true;
            runOnUiThread(() -> requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 2));
            return false;
        }
        /** The page says whether the microphone is wanted (Band tab visible, a contact or warm-up open, "My key" chosen). */
        @JavascriptInterface public void micOn(boolean on) {
            if (on) mic().start(); else if (mic != null && mic.running() && !mic.recording() && !mic.warming()) mic.stop();
        }
        /** Records one calibration step: "held", "quiet" or "band". Returns "" or a message. */
        @JavascriptInterface public String micRecord(String kind, double seconds) {
            return mic().record(kind.equals("held") ? 0 : kind.equals("quiet") ? 1 : 2, seconds);
        }
        @JavascriptInterface public String micCalibrate() {
            try {
                Mic m = mic();
                boolean ok = m.calibrate();
                JSONObject o = new JSONObject();
                o.put("ok", ok); o.put("pitch", Math.round(m.ear.pitch())); o.put("snr", Math.round(m.ear.snrDb())); o.put("leakOk", m.ear.leakOk());
                return o.toString();
            } catch (Exception e) { return "{\"ok\":false}"; }
        }
        /** Learns the user's hand: call with listening on, send the text three times, then fistDone(). */
        @JavascriptInterface public void fistStart() { Mic m = mic(); m.start(); m.decoder[0].reset(); m.heard = ""; m.learning = true; }
        @JavascriptInterface public String fistDone(String text) {
            Mic m = mic();
            m.learning = false;
            KeyDecoder d = m.decoder[0];
            java.util.List<Long> marks = new java.util.ArrayList<>(), gaps = new java.util.ArrayList<>();
            for (int i = 0; i < d.marks(); i++) {
                marks.add(Math.round(d.markEndMs(i) - d.markStartMs(i)));
                if (i + 1 < d.marks()) gaps.add(Math.round(d.markStartMs(i + 1) - d.markEndMs(i)));
            }
            KeyDecoder.Fist5 f = KeyDecoder.Fist5.learn(marks, gaps, text);
            d.reset();
            if (f == null) return "";
            prefs.edit().putString("fist5", f.toString()).apply();
            m.decoder[0] = new KeyDecoder(prefs.getInt("sendwpm", 15), f);
            return String.format(java.util.Locale.ROOT, "Your dashes are about %.1f dots; I will read them that way.", f.dashDots());
        }
        @JavascriptInterface public void warmUp(boolean on) { Mic m = mic(); if (on) m.start(); m.warm(on); }
        /** State for the set-up, the warm-up and the "You sent" line. */
        @JavascriptInterface public String micState() {
            try {
                JSONObject o = new JSONObject();
                Mic m = mic;
                o.put("running", m != null && m.running());
                o.put("perm", checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED);
                o.put("calibrated", !prefs.getString("keycal", "").isEmpty());
                o.put("fist", !prefs.getString("fist5", "").isEmpty());
                if (m != null) {
                    o.put("recording", m.recording()); o.put("key", m.keyDown); o.put("heard", m.heard); o.put("sent", m.sent); o.put("status", m.status);
                    o.put("have0", m.have(0)); o.put("have1", m.have(1)); o.put("have2", m.have(2));
                    o.put("warming", m.warming()); o.put("warm", m.warmText());
                    o.put("pitch", Math.round(m.ear.pitch()));
                }
                return o.toString();
            } catch (Exception e) { return "{}"; }
        }
        /** Keeps the last over's timings and what the user meant (timings only, never sound), up to 50. */
        @JavascriptInterface public void notWhatISent(String meant) {
            Mic m = mic;
            if (m == null || m.lastJson().isEmpty()) return;
            try {
                org.json.JSONArray a = new org.json.JSONArray(prefs.getString("saved", "[]"));
                JSONObject o = new JSONObject(m.lastJson()); o.put("meant", meant == null ? "" : meant.toUpperCase());
                a.put(o);
                org.json.JSONArray keep = new org.json.JSONArray();
                for (int i = Math.max(0, a.length() - 50); i < a.length(); i++) keep.put(a.get(i));
                prefs.edit().putString("saved", keep.toString()).apply();
            } catch (Exception ignored) { }
        }
        /** Shares the saved overs as JSON, for tests/data/fist/. */
        @JavascriptInterface public void exportSaved() {
            String t = prefs.getString("saved", "[]");
            runOnUiThread(() -> startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t).putExtra(Intent.EXTRA_SUBJECT, "CW News key timings"), "Export")));
        }
        // ---- copy practice and feedback on sending ----

        /**
         * Checks what the user copied of the last contact they heard: answers is a JSON list of two lists (one per
         * station) of call, name, QTH and report. Returns the result with the average of the last ten checks.
         */
        @JavascriptInterface public String copyAnswer(int id, String answers) {
            Band b = CwService.band;
            CopyCheck c = b == null ? null : b.copyCheck();
            if (c == null || c.id != id || c.done) return "{\"error\":\"That contact can no longer be checked.\"}";
            try {
                org.json.JSONArray a = new org.json.JSONArray(answers);
                String[][] you = new String[2][4];
                for (int k = 0; k < 2 && k < a.length(); k++) { org.json.JSONArray r = a.optJSONArray(k); for (int f = 0; f < 4 && r != null && f < r.length(); f++) you[k][f] = r.optString(f, ""); }
                int[][] m = c.grade(you);
                c.done = true;
                int score = c.score(m);
                String hist = prefs.getString("copyhist", "");
                hist = (hist.isEmpty() ? "" : hist + ",") + score;
                String[] all = hist.split(",");
                StringBuilder keep = new StringBuilder(); int sum = 0, n = 0;
                for (int i = Math.max(0, all.length - 10); i < all.length; i++) { if (keep.length() > 0) keep.append(','); keep.append(all[i]); sum += Integer.parseInt(all[i]); n++; }
                prefs.edit().putString("copyhist", keep.toString()).putInt("copychecks", prefs.getInt("copychecks", 0) + 1).apply();
                JSONObject o = new JSONObject(c.resultJson(you, m));
                o.put("avg", Math.round(sum / (double) n)); o.put("n", n); o.put("total", prefs.getInt("copychecks", 0));
                return o.toString();
            } catch (Exception e) { return "{\"error\":\"Could not read the answers.\"}"; }
        }
        /** Not now: the last contact heard is not offered again. */
        @JavascriptInterface public void copySkip(int id) { Band b = CwService.band; CopyCheck c = b == null ? null : b.copyCheck(); if (c != null && c.id == id) c.done = true; }
        /** Feedback on sending: the last keyed over and the average of the last ten, with advice. */
        @JavascriptInterface public String hand() { synchronized (handLock) { return Hand.json(Hand.parseAll(prefs.getString("hand", ""))); } }

        @JavascriptInterface public String log() { try { return db.logJson(200); } catch (Exception e) { return "[]"; } }
        @JavascriptInterface public String logSummary() { return "{\"contacts\":" + db.logCount() + ",\"countries\":" + db.logCountries() + "}"; }
        /** The awards, from the whole log. */
        @JavascriptInterface public String awards() {
            try { return Logbook.awardsJson(db.logRecs(0), CwService.regulars); } catch (Exception e) { return "[]"; }
        }
        /** The band's regulars with where and when to find them; [] until the band has started once. */
        @JavascriptInterface public String regulars() {
            Regulars r = CwService.regulars != null ? CwService.regulars : CwService.regulars(prefs, Math.max(0, Math.min(Prop.REGION.length - 1, prefs.getInt("region", 0))));
            return r.listJson();
        }
        /** Shares the whole log as an ADIF file through the share sheet. Returns "" or a message for the page. */
        @JavascriptInterface public String exportAdif() {
            try {
                java.util.List<Logbook.Rec> recs = db.logRecs(0);
                if (recs.isEmpty()) return "The log is empty.";
                String version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
                String text = Logbook.adif(recs, profile().call, version, System.currentTimeMillis());
                String name = "cwnews-log-" + Logbook.stamp(System.currentTimeMillis(), "yyyyMMdd") + ".adi";
                java.io.File dir = LogFile.dir(MainActivity.this);
                java.io.File[] old = dir.listFiles();
                if (old != null) for (java.io.File f : old) f.delete();
                try (java.io.Writer w = new java.io.OutputStreamWriter(new java.io.FileOutputStream(new java.io.File(dir, name)), java.nio.charset.StandardCharsets.UTF_8)) { w.write(text); }
                android.net.Uri u = LogFile.uri(name);
                Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, u).putExtra(Intent.EXTRA_SUBJECT, "CW News log (ADIF, simulated practice contacts)")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                send.setClipData(android.content.ClipData.newRawUri(name, u));
                runOnUiThread(() -> startActivity(Intent.createChooser(send, "Export the log")));
                return "";
            } catch (Exception e) { return "The log could not be exported."; }
        }
        @JavascriptInterface public void command(String a) {
            if (a.equals(CwService.PLAY) || a.equals(CwService.TOGGLE) || a.equals(CwService.REPLAY)) runOnUiThread(MainActivity.this::askNotifications);
            service(a, -1);
        }
        @JavascriptInterface public void playStory(String id) { runOnUiThread(MainActivity.this::askNotifications); service(CwService.PLAY_ID, Long.parseLong(id)); }
        @JavascriptInterface public String feeds() { try { return db.feedsJson(); } catch (Exception e) { return "[]"; } }
        @JavascriptInterface public String recent() { try { return db.recentJson(LIST); } catch (Exception e) { return "[]"; } }
        @JavascriptInterface public String addFeed(String url, String name) {
            try {
                String u = FeedParser.validateUrl(url);
                long id = db.addFeed(u, name.trim());
                if (id == -1) return "That feed is already in the list";
                new Thread(() -> Refresher.single(MainActivity.this, id), "add-feed").start();
                return "";
            } catch (FeedParser.FeedException e) { return e.getMessage(); }
        }
        @JavascriptInterface public String editFeed(String id, String url, String name) {
            try {
                String u = FeedParser.validateUrl(url);
                long n = Long.parseLong(id);
                if (!db.editFeed(n, u, name.trim())) return "That feed is already in the list";
                new Thread(() -> Refresher.single(MainActivity.this, n), "edit-feed").start();
                return "";
            } catch (FeedParser.FeedException e) { return e.getMessage(); }
        }
        @JavascriptInterface public void setFeedEnabled(String id, boolean on) { db.setEnabled(Long.parseLong(id), on); }
        @JavascriptInterface public void removeFeed(String id) { db.removeFeed(Long.parseLong(id)); }
        @JavascriptInterface public void refresh() { new Thread(() -> { try { Refresher.all(MainActivity.this); } catch (Throwable ignored) { } }, "refresh").start(); }
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code != PICK_STORY) return;
        if (result != RESULT_OK || data == null || data.getData() == null) { storyPicked("{\"cancelled\":true}"); return; }
        android.net.Uri uri = data.getData();
        new Thread(() -> {
            String r = Stories.add(this, uri);
            try {
                String id = new JSONObject(r).optString("id", "");
                if (!id.isEmpty()) {
                    // An added story is the one you want to hear: it becomes the story on 7010 kHz.
                    prefs.edit().putString("story", id).commit();
                    if (!CwService.status.equals(CwService.STOPPED)) service(CwService.APPLY, -1);
                }
            } catch (org.json.JSONException ignored) { }
            storyPicked(r);
        }, "add-story").start();
    }

    /** Real weather was just turned on: fetch it now rather than at the next hourly check. */
    private void wxFetchNow() {
        new Thread(() -> { if (WxFetch.weather(prefs, true)) wxApplied(); else wxFound("{\"status\":" + JSONObject.quote(WxFetch.status(prefs)) + "}"); }, "wx-fetch").start();
    }

    /** A new report: onto the band now (it goes out with the next bulletin), and the new status to the page. */
    private void wxApplied() {
        Band b = CwService.band;
        if (b != null) WxFetch.apply(prefs, b, CwService.profile.qth);
        wxFound("{\"status\":" + JSONObject.quote(WxFetch.status(prefs)) + "}");
    }

    private void wxFound(String json) {
        runOnUiThread(() -> web.evaluateJavascript("typeof onWxFound==='function'&&onWxFound(" + json + ")", null));
    }

    /** Tells the page how adding a story went. */
    private void storyPicked(String json) {
        runOnUiThread(() -> web.evaluateJavascript("typeof onStoryPicked==='function'&&onStoryPicked(" + json + ")", null));
    }

    @Override protected void onDestroy() { web.destroy(); super.onDestroy(); }
}
