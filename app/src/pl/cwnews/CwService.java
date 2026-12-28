package pl.cwnews;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.Icon;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import java.util.concurrent.ConcurrentLinkedQueue;

/** Foreground media playback: keeps CW running with the screen off and answers headset and lock-screen controls. */
public class CwService extends Service implements AudioManager.OnAudioFocusChangeListener {
    static final String PLAY = "play", PAUSE = "pause", TOGGLE = "toggle", STOP = "stop", NEXT = "next", PREV = "prev", PLAY_ID = "playId", APPLY = "apply", REPLAY = "replay";
    static final String STOPPED = "stopped", PLAYING = "playing", PAUSED = "paused", WAITING = "waiting";
    static final int RATE = 48000; private static final int BLOCK = 480, BETWEEN_STORIES_S = 2, WAIT_POLL_S = 5, SAVE_EVERY_S = 10;
    private static final double DUCK = 0.3;
    private static final String CH = "cw";

    static volatile String status = STOPPED, title = "", source = "", error = "";
    /** True while the audio runs in this process. A new process starts with false, which is how the page learns that Android closed the app while it played. */
    static volatile boolean running;
    static volatile long storyId = PlaybackQueue.NONE;
    static volatile int word, words;
    /** The words of the story being sent, as they are keyed, for the page's read-along; empty when they do not match. */
    static volatile String[] sent = new String[0];
    /** The band being played, or null; the dial is where the receiver is tuned (kHz). */
    static volatile Band band;
    /** The band's regulars, made once per install from a saved seed, with what they remember of the user. */
    static volatile Regulars regulars;
    static volatile double dial = Band.NEWS;
    /** Receiver incremental tuning in Hz: the receiver listens this far from the dial. */
    static volatile int rit;
    /** For the front panel: the receiver's meter, and how much of the time the bulletin was keyed since last read. */
    static volatile double meter;
    static final java.util.concurrent.atomic.AtomicInteger newsOn = new java.util.concurrent.atomic.AtomicInteger(), newsAll = new java.util.concurrent.atomic.AtomicInteger();
    /** The same for the user's own key, for the trace of your signal on the waterfall. */
    static final java.util.concurrent.atomic.AtomicInteger txOn = new java.util.concurrent.atomic.AtomicInteger(), txAll = new java.util.concurrent.atomic.AtomicInteger();
    /** When the user last turned the knob or moved RIT, and whether the receiver follows the strongest station (the "follow" setting). */
    static volatile long lastUserTune;
    static volatile int follow;
    /** The user's own station, rebuilt whenever the settings are applied. */
    static volatile Profile profile = Profile.defaults();
    /** The story on the band's story station ("asset:NAME", "file:NAME"), once it is loaded; "" for none. */
    static volatile String storyOn = "";
    /** Where the receiver actually listens, in kHz. */
    static double rxKhz() { return dial + rit / 1000.0; }

    private static Elmer elmer;
    /** The user's Elmer: one operator for good, made from a seed kept in the settings. */
    static synchronized Elmer elmer(android.content.SharedPreferences prefs) {
        long seed = prefs.getLong("elmerSeed", 0);
        if (seed == 0) { seed = System.nanoTime() | 1; prefs.edit().putLong("elmerSeed", seed).apply(); }
        if (elmer == null || elmer.seed != seed) elmer = Elmer.of(seed, new Qso.Scene(0, 12));
        return elmer;
    }
    /** He sends his characters at the user's speed, between 15 and 20 WPM, with wide spacing. */
    static int elmerWpm(android.content.SharedPreferences prefs) { return Math.max(15, Math.min(20, prefs.getInt("wpm", 20))); }
    /** His spacing: the user's own Farnsworth speed, moved by what he learned about them in the skeds. */
    static int elmerEff(android.content.SharedPreferences prefs) { return Elmer.Memory.load(prefs.getString("elmerMem", "")).effFor(prefs.getInt("eff", 12), elmerWpm(prefs)); }
    /** Split: where the user transmits when it is not the dial (NaN: on the dial). Set by TX here, cleared by TX off. */
    static volatile double split = Double.NaN;
    /** Where the user's signal goes out: on their own pile-up, its frequency; else the split frequency or the dial. */
    static double txKhz() {
        Band b = band;
        double p = b == null ? Double.NaN : b.pileKhz();
        if (!Double.isNaN(p)) return p;
        double s = split;
        return Double.isNaN(s) ? dial : s;
    }

    private final ConcurrentLinkedQueue<Runnable> cmds = new ConcurrentLinkedQueue<>();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final PlaybackQueue queue = new PlaybackQueue();
    /** Loads and parses stories off the audio thread, one request after another, so the last choice wins. */
    private final java.util.concurrent.ExecutorService storyLoader = java.util.concurrent.Executors.newSingleThreadExecutor();
    /** The story asked for and the band it was given to. */
    private String storyWant = "";
    private Band storyBand;
    private Db db;
    private SharedPreferences prefs;
    /** The audio mix, so the Activity can key the user's transmitter into it. */
    static volatile Engine engine;
    /** The user's key goes down or up (heard through the microphone). */
    static void Engine_key(boolean down) { Engine e = engine; if (e != null) e.key(down); }
    private Thread thread;
    private volatile boolean alive, paused;
    private boolean resumeOnGain, autoAdvance = true, announce = true, finishedRestore;
    private int mode, gap, abbr;
    private double wpm = 20, eff = 12, volume = 0.8, duck = 1;
    private long notBefore = 0, lastRefresh, lastSave, lastTitles, sleepAt;
    private int followBlocks, liveBlocks;
    private volatile java.util.List<String> titles = new java.util.ArrayList<>();
    private int titleAt;
    private int refreshMin = 30;
    private MediaSession session;
    private AudioManager am;
    private AudioFocusRequest focus;
    private PowerManager.WakeLock wake;
    private boolean noisyOn;

    private final BroadcastReceiver noisy = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { setPaused(true); noteStop("Paused: the headphones were disconnected."); } // don't switch to the speaker
    };

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        db = Db.get(this);
        prefs = getSharedPreferences("cw", MODE_PRIVATE);
        am = getSystemService(AudioManager.class);
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(CH, "Playback", NotificationManager.IMPORTANCE_LOW));
        session = new MediaSession(this, "cwnews");
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { command(PLAY, -1); }
            @Override public void onPause() { command(PAUSE, -1); }
            @Override public void onStop() { command(STOP, -1); }
            @Override public void onSkipToNext() { command(NEXT, -1); }
            @Override public void onSkipToPrevious() { command(PREV, -1); }
        }, main);
        session.setActive(true);
        focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attrs()).setOnAudioFocusChangeListener(this, main).setWillPauseWhenDucked(false).build();
        wake = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "cwnews:play");
    }

    private static AudioAttributes attrs() {
        return new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
    }

    @Override public int onStartCommand(Intent in, int flags, int id) {
        goForeground();
        String a = in == null ? null : in.getAction();
        if (a == null) { if (thread == null) stopSelf(); return START_NOT_STICKY; }
        command(a, in.getLongExtra("id", -1));
        return START_NOT_STICKY;
    }

    private void goForeground() {
        Notification n = notification();
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            else startForeground(1, n);
        } catch (RuntimeException e) { error = "Android refused background playback: " + e.getMessage(); }
    }

    private void command(String a, long id) {
        switch (a) {
            case PLAY: start(); setPaused(false); break;
            case PAUSE: setPaused(true); break;
            case TOGGLE: if (thread == null || paused) { start(); setPaused(false); } else setPaused(true); break;
            case STOP: stopAll(); break;
            case NEXT: if (thread != null) cmds.add(() -> skip(true)); else stopIfIdle(); break;
            case PREV: if (thread != null) cmds.add(() -> skip(false)); else stopIfIdle(); break;
            case PLAY_ID: start(); setPaused(false); cmds.add(() -> { engine.clear(); gap = 0; load(queue.jump(id), 0); }); break;
            case REPLAY: start(); setPaused(false); cmds.add(() -> { engine.clear(); db.replayAll(); queue.reset(); gap = 0; }); break;
            case APPLY: if (thread != null) cmds.add(this::readSettings); else stopIfIdle(); break;
            default: break;
        }
    }
    private final java.util.ArrayDeque<Long> faults = new java.util.ArrayDeque<>();

    /**
     * The band threw: it is made again from the settings, and the fault is noted for the page (so it can be reported).
     * Returns false after five faults in ten minutes, and then playing stops as before.
     */
    private boolean bandFault(RuntimeException e) {
        long now = System.currentTimeMillis();
        while (!faults.isEmpty() && now - faults.peekFirst() > 600000) faults.pollFirst();
        faults.addLast(now);
        if (faults.size() > 5) return false;
        StackTraceElement[] st = e.getStackTrace();
        String where = st.length == 0 ? "" : " in " + st[0].getClassName().replace("pl.cwnews.", "") + "." + st[0].getMethodName() + ":" + st[0].getLineNumber();
        prefs.edit().putString("stopWhy", "Recovered: the band hit a fault (" + e.getClass().getSimpleName() + where + ") and started afresh; the sound went on. Please report this.")
            .putLong("stopAt", now).putBoolean("stopKill", false).apply();
        Band b = band;
        band = null;
        if (b == null || engine == null) return true;
        engine.setBand(null);
        readSettings();
        return true;
    }

    /** Remembers why playing stopped without the user asking, for the page to show next time. */
    private void noteStop(String why) { prefs.edit().putString("stopWhy", why).putLong("stopAt", System.currentTimeMillis()).putBoolean("stopKill", false).apply(); }

    private void stopIfIdle() { if (thread == null) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); } }

    private synchronized void start() {
        if (thread != null) return;
        if (am.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) { error = "Another app is holding the audio (a call?)."; stopIfIdle(); return; }
        error = "";
        running = true;
        prefs.edit().putBoolean("playing", true).remove("stopWhy").apply();
        wake.acquire();
        if (!noisyOn) { registerReceiver(noisy, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)); noisyOn = true; }
        alive = true; paused = false; finishedRestore = false;
        thread = new Thread(this::loop, "cw-audio");
        thread.setPriority(Thread.MAX_PRIORITY);
        thread.start();
    }

    private void setPaused(boolean p) {
        if (thread == null) return;
        paused = p;
        if (p) { resumeOnGain = false; am.abandonAudioFocusRequest(focus); }
        else am.requestAudioFocus(focus);
        applyPause(p);
    }
    private void applyPause(boolean p) {
        cmds.add(() -> { engine.hold(p); engine.setAudible(!p); savePosition(); publish(); });
    }

    private void stopAll() {
        alive = false;
        Thread t;
        synchronized (this) { t = thread; }
        if (t == null) { finishService(); return; }
        new Thread(() -> {
            try { t.join(1500); } catch (InterruptedException ignored) { }
            main.post(this::finishService);
        }, "cw-stop").start();
    }
    private void finishService() {
        synchronized (this) { thread = null; }
        running = false;
        prefs.edit().putBoolean("playing", false).apply();
        band = null; storyOn = ""; storyWant = ""; storyBand = null;
        status = STOPPED; storyId = PlaybackQueue.NONE; title = ""; source = ""; word = 0; words = 0; sent = new String[0];
        am.abandonAudioFocusRequest(focus);
        if (noisyOn) { unregisterReceiver(noisy); noisyOn = false; }
        if (wake.isHeld()) wake.release();
        session.setPlaybackState(new PlaybackState.Builder().setState(PlaybackState.STATE_STOPPED, 0, 0).build());
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    @Override public void onAudioFocusChange(int change) {
        if (thread == null) return;
        switch (change) {
            case AudioManager.AUDIOFOCUS_LOSS:
                setPaused(true); noteStop("Paused: another app started playing sound."); break;
            case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT:
                if (!paused) { paused = true; resumeOnGain = true; applyPause(true); }
                break;
            case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK:
                duck = DUCK; cmds.add(() -> engine.volume = volume * duck); break;
            case AudioManager.AUDIOFOCUS_GAIN:
                duck = 1; cmds.add(() -> engine.volume = volume * duck);
                if (resumeOnGain) { resumeOnGain = false; paused = false; applyPause(false); }
                break;
            default: break;
        }
    }

    private void readSettings() {
        double w = prefs.getInt("wpm", 20), e = Math.min(w, prefs.getInt("eff", 12));
        int m = prefs.getInt("mode", TextNorm.HEADLINE);
        boolean ann = prefs.getBoolean("announce", true);
        int ab = prefs.getInt("abbr", Abbrev.LIGHT);
        boolean timingChanged = w != wpm || e != eff, textChanged = m != mode || ann != announce || ab != abbr;
        wpm = w; eff = e; engine.setSpeed(w, e); mode = m; announce = ann; abbr = ab;
        autoAdvance = prefs.getBoolean("auto", true);
        volume = prefs.getInt("volume", 80) / 100.0;
        refreshMin = prefs.getInt("refresh", 30);
        notBefore = Refresher.notBefore(prefs);
        engine.toneHz = prefs.getInt("pitch", 600);
        // Relay clicks under the tone: the news, the story station and the user's sending (the paddle reads it too).
        engine.relay = prefs.getInt("relay", 0) == 1;
        engine.volume = volume * duck;
        // 2.29.0: the range moved down 14 dB (what was the lowest, -40, is now the middle and the default).
        engine.bedDb = Math.max(-54, Math.min(-26, prefs.getInt("bedDb", -40)));
        engine.setBed(prefs.getInt("bed", Bed.BAND));
        // The filter is the user's choice and starts wide (1.6 kHz). The rest of the receiver is fixed: CW side, slow AGC, no shift, peak filter or blanker.
        engine.width = Math.max(Rx.WIDE, Math.min(Rx.VERY_WIDE, prefs.getInt("filter", Rx.WIDE)));
        // 2.31.0: the thumbwheel's width in Hz, starting from the old Filter choice.
        engine.bwHz = bw(prefs);
        engine.agc = Rx.AGC_SLOW;
        engine.shift = 0;
        engine.apf = false;
        engine.nb = false;
        engine.side = 0;
        follow = prefs.getInt("follow", 0);
        Profile d = Profile.defaults();
        profile = new Profile(prefs.getString("mycall", d.call), prefs.getString("myname", d.name), prefs.getString("myqth", d.qth), prefs.getString("myrig", d.rig), prefs.getString("myant", d.ant),
            prefs.getInt("power", d.power), prefs.getInt("sendwpm", d.sendWpm), prefs.getInt("manners", d.manners), prefs.getInt("sendwith", d.sendWith));
        sleepAt = prefs.getLong("sleepAt", 0);
        {   // The band is always on; the news is one of its stations, at 7020 kHz.
            if (band == null) {
                band = new Band(RATE, System.nanoTime(), java.util.Calendar.getInstance().get(java.util.Calendar.MONTH), () -> {
                    java.util.List<String> t = titles;
                    return t.isEmpty() ? null : t.get(titleAt++ % t.size());
                });
                loadTitles();
                setBandClock();
            }
            int region = Math.max(0, Math.min(Prop.REGION.length - 1, prefs.getInt("region", 0)));
            band.setPlace(Prop.REGION[region][0], Prop.REGION[region][1]);
            band.setRegulars(regulars(prefs, region));
            band.setDx(true);   // now and then a rare station works split in the low part of the band
            band.setRelay(prefs.getInt("relay", 0) == 1);
            // Radar and ionospheric sweeps (Sometimes by default), and echoes on signals from far away.
            band.setManMade(prefs.getInt("manmade", Radar.SOMETIMES));
            band.setEchoes(true);
            band.setBinaural(true);   // 2.31.0: always binaural (the owner listens on headphones; on a speaker it is harmless)
            // The Elmer lives on 7028 with the slow corner around him (on by default).
            band.setElmer(elmer(prefs), elmerWpm(prefs), elmerEff(prefs));
            band.setSlowCorner(prefs.getInt("slowCorner", 1) == 1);
            band.setActivity(2);
            band.setSpeed(wpm, eff);
            // A busy band; the weather is the user's choice, summer static by default (a new key, so that older choices do not apply). No real space weather.
            band.setWeather(prefs.getInt("weather2", Sky.STATIC));
            band.setKp(Double.NaN);
            // The band chosen last (40 m by default); its own beacons and openings start with it.
            band.setHf(prefs.getInt("hf", Hf.M40));
            engine.setBand(band);
            applyStory(band);
            applyWx();
        }
        if ((timingChanged || textChanged) && engine.hasStory() && storyId != PlaybackQueue.NONE) {
            load(storyId, textChanged ? 0 : engine.word());
        }
    }

    /**
     * The regulars: the seed and the region they live around are saved the first time, so they are the same people
     * on every later day, even if the user changes region. What they remember is saved after each contact ("regmem").
     */
    static synchronized Regulars regulars(android.content.SharedPreferences prefs, int region) {
        if (regulars != null) return regulars;
        long seed = prefs.getLong("regseed", 0);
        if (seed == 0) {
            seed = new java.util.Random().nextLong() | 1;
            prefs.edit().putLong("regseed", seed).putInt("regregion", region).apply();
        }
        int rr = Math.max(0, Math.min(Prop.REGION.length - 1, prefs.getInt("regregion", region)));
        Regulars g = new Regulars(seed, new Qso.Scene(0, 12, Prop.REGION[rr][0], Prop.REGION[rr][1], false, false));
        g.loadMemory(prefs.getString("regmem", ""));
        regulars = g;
        return g;
    }

    /**
     * Puts the chosen story on the band's story station at its saved position. Reading and parsing a net takes a
     * moment, so it is done on the loader thread; the band takes it whenever it is ready.
     */
    private void applyStory(Band b) {
        String want = prefs.getString("story", "");
        if (!Script.validId(want)) want = "";
        if (want.equals(storyWant) && b == storyBand) return;
        savePosition();
        storyWant = want; storyBand = b;
        final String id = want;
        final int line = id.isEmpty() ? 0 : prefs.getInt(Stories.lineKey(id), 0);
        storyLoader.execute(() -> {
            if (band != b) return;
            Script s = id.isEmpty() ? null : Stories.load(this, id);
            storyOn = "";   // no saving while the band changes story: the old position was saved above
            b.setStory(s, line);
            storyOn = s == null || band != b ? "" : id;
        });
    }

    /** Tells the band the month and UTC hour, so greetings and weather on it fit the time of day. */
    /**
     * The weather station at 7017 kHz: today's report (or made-up weather) on the band, and the hourly fetch when it
     * is due, on its own thread. The report reaches the band with its next bulletin.
     */
    private void applyWx() {
        Band b = band;
        Profile pr = profile;
        if (b == null) return;
        String qth = pr == null ? "" : pr.qth;
        WxFetch.apply(prefs, b, qth);
        if (WxFetch.due(prefs)) new Thread(() -> { try { if (WxFetch.weather(prefs, false)) WxFetch.apply(prefs, b, qth); } catch (Throwable ignored) { } }, "weather").start();
    }

    /** The filter width in Hz: the wheel's, or the old Filter choice's. */
    static int bw(SharedPreferences p) { return Math.max(Rx.MIN_BW, Math.min(Rx.MAX_BW, p.getInt("bw", Rx.bwOf(Math.max(Rx.WIDE, Math.min(Rx.VERY_WIDE, p.getInt("filter", Rx.WIDE))))))); }

    private void setBandClock() {
        Band b = band;
        if (b == null) return;
        java.util.Calendar c = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"));
        b.setYear(c.get(java.util.Calendar.YEAR));
        b.setClock(c.get(java.util.Calendar.MONTH), c.get(java.util.Calendar.DAY_OF_MONTH), c.get(java.util.Calendar.DAY_OF_WEEK) - java.util.Calendar.SUNDAY,
            c.get(java.util.Calendar.HOUR_OF_DAY) + c.get(java.util.Calendar.MINUTE) / 60.0);
    }

    private void loadTitles() {
        lastTitles = System.currentTimeMillis();
        new Thread(() -> { try { titles = db.recentTitles(30); } catch (RuntimeException ignored) { } }, "titles").start();
    }

    private boolean load(long id, int startWord) {
        Db.Story s = id == PlaybackQueue.NONE ? null : db.story(id);
        if (s == null) return false;
        if (TextNorm.forMorse(s.title).isEmpty()) { db.markHeard(id); return false; } // nothing in this headline can be sent
        String text = TextNorm.story(s.source, s.title, s.summary, mode, announce, abbr);
        Keying k = Keying.build(text, new Timing(wpm, eff), RATE);
        boolean wasHeld = paused;
        engine.load(k, startWord);
        engine.hold(wasHeld);
        storyId = id; title = s.title; source = s.source;
        words = engine.words(); word = engine.word();
        java.util.List<String> w = Morse.words(text);
        sent = w.size() == words ? w.toArray(new String[0]) : new String[0];
        savePosition();
        publish();
        return true;
    }

    private void restoreOrNext() {
        if (!finishedRestore) {
            finishedRestore = true;
            long last = prefs.getLong("lastId", PlaybackQueue.NONE);
            if (last != PlaybackQueue.NONE && !db.isHeard(last)) {
                queue.setCurrent(last);
                if (load(last, prefs.getInt("lastWord", 0))) return;
            }
        }
        long id = queue.next(db_next);
        if (id == PlaybackQueue.NONE || !load(id, 0)) {
            if (id == PlaybackQueue.NONE) {
                storyId = PlaybackQueue.NONE; title = ""; source = ""; word = 0; words = 0; sent = new String[0];
                gap = WAIT_POLL_S * RATE;
                if (status != WAITING) publish();
            }
        }
    }
    private final PlaybackQueue.Provider db_next = () -> db.nextUnheard(notBefore);

    private void skip(boolean forward) {
        long cur = queue.current();
        if (forward && cur != PlaybackQueue.NONE) db.markHeard(cur);
        engine.clear();
        gap = 0;
        if (forward) restoreOrNextAfterSkip();
        else if (!load(queue.previous(), 0)) gap = 0;
    }
    private void restoreOrNextAfterSkip() { finishedRestore = true; restoreOrNext(); }

    private void finishStory() {
        if (storyId != PlaybackQueue.NONE) db.markHeard(storyId);
        engine.clear();
        if (autoAdvance) gap = BETWEEN_STORIES_S * RATE;
        else { paused = true; engine.setAudible(false); long id = queue.next(db_next); if (id != PlaybackQueue.NONE) load(id, 0); publish(); }
    }

    private void savePosition() {
        if (storyId != PlaybackQueue.NONE) prefs.edit().putLong("lastId", storyId).putInt("lastWord", word).apply();
        saveStoryLine();
        lastSave = System.currentTimeMillis();
    }

    /** Keeps the story station's position, so a net of many hours resumes where it was. */
    private void saveStoryLine() {
        String id = storyOn;
        Band b = band;
        if (!id.isEmpty() && b != null) prefs.edit().putInt(Stories.lineKey(id), b.storyLine()).apply();
    }

    private void loop() {
        AudioTrack track = null;
        try {
            engine = new Engine(RATE, System.nanoTime(), BLOCK);
            int min = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT);
            track = new AudioTrack.Builder().setAudioAttributes(attrs())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).setEncoding(AudioFormat.ENCODING_PCM_FLOAT).build())
                .setBufferSizeInBytes(Math.max(min, RATE * 8 * 15 / 100)).setTransferMode(AudioTrack.MODE_STREAM).build();
            if (track.getState() != AudioTrack.STATE_INITIALIZED) throw new IllegalStateException("audio output did not start");
            readSettings();
            engine.setAudible(true);
            track.play();
            lastRefresh = System.currentTimeMillis();
            dial = prefs.getFloat("dial", (float) Band.NEWS);
            Hf on = Hf.of(prefs.getInt("hf", Hf.M40));
            if (dial < on.lo || dial > on.hi) dial = on.start;
            float[] buf = new float[2 * BLOCK];
            boolean trackOn = true;
            String shown = "";
            while (alive) {
                for (Runnable c; (c = cmds.poll()) != null; ) c.run();
                if (!paused) {
                    if (engine.storyDone()) finishStory();
                    if (!paused && !engine.hasStory()) {
                        if (gap > 0) gap -= BLOCK; else restoreOrNext();
                    }
                }
                if (paused && engine.silent()) {
                    if (trackOn) { track.pause(); trackOn = false; }
                    meter = 0;
                    status = PAUSED;
                    if (!shown.equals(PAUSED)) { shown = PAUSED; publish(); }
                    Thread.sleep(30);
                    continue;
                }
                if (!trackOn) { track.play(); trackOn = true; }
                Band fb = band;
                try {
                if (fb != null && ++liveBlocks % 100 == 0) fb.tickLive();
                // Waits the chosen time of quiet on the frequency (and as long after the user last tuned) before moving.
                double wait = Band.followDelayS(follow);
                if (wait > 0 && fb != null && !paused && ++followBlocks % 50 == 0 && !engine.newsHeard()
                    && System.currentTimeMillis() - lastUserTune > Math.max(20, wait) * 1000) {
                    double f = fb.follow(rxKhz(), wait, Math.max(75, 2.5 * wait));
                    if (!Double.isNaN(f)) { dial = f - rit / 1000.0; prefs.edit().putFloat("dial", (float) dial).apply(); }
                }
                if (sleepAt > 0) {
                    long left = sleepAt - System.currentTimeMillis();
                    if (left <= 0) {
                        sleepAt = 0;
                        prefs.edit().putLong("sleepAt", 0).putInt("sleep", 0).apply();
                        noteStop("Stopped by the sleep timer (Settings > Sound).");
                        main.post(this::stopAll);
                    } else engine.volume = volume * duck * Math.min(1, left / 20000.0);
                }
                engine.dialKhz = rxKhz();
                engine.render(buf, BLOCK);
                } catch (RuntimeException e) {
                    // A fault in the made-up band must not end the listening: the band starts afresh and the sound goes on.
                    if (!bandFault(e)) throw e;
                    java.util.Arrays.fill(buf, 0);
                }
                meter = engine.meter();
                newsAll.addAndGet(BLOCK); newsOn.addAndGet((int) Math.round(engine.takeNewsDuty() * BLOCK));
                txAll.addAndGet(BLOCK); txOn.addAndGet((int) Math.round(engine.takeTxDuty() * BLOCK));
                int off = 0;
                while (off < buf.length && alive) {
                    int n = track.write(buf, off, buf.length - off, AudioTrack.WRITE_BLOCKING);
                    if (n < 0) throw new IllegalStateException("audio write error " + n);
                    off += n;
                }
                word = engine.word();
                String now = paused ? PAUSED : engine.hasStory() ? PLAYING : storyId == PlaybackQueue.NONE && gap > 0 ? WAITING : PLAYING;
                status = now;
                if (!shown.equals(now)) { shown = now; publish(); }
                long t = System.currentTimeMillis();
                if (band != null && t - lastTitles > 300000) { loadTitles(); setBandClock(); applyWx(); }
                if (t - lastSave > SAVE_EVERY_S * 1000L) savePosition();
                if (refreshMin > 0 && t - lastRefresh > refreshMin * 60000L) {
                    lastRefresh = t;
                    new Thread(() -> { try { Refresher.all(this); } catch (Throwable ignored) { } }, "refresh").start();
                }
            }
            // Fade out instead of cutting the waveform.
            engine.hold(true); engine.setAudible(false);
            for (int i = 0; i < 40 && !engine.silent(); i++) { engine.render(buf, BLOCK); track.write(buf, 0, buf.length, AudioTrack.WRITE_BLOCKING); }
            savePosition();
        } catch (Exception | Error e) {
            error = "Playback stopped: " + e.getMessage();
            noteStop(error);
            main.post(this::stopAll);
        } finally {
            if (track != null) { try { track.stop(); } catch (Exception ignored) { } track.release(); }
        }
    }

    private void publish() { main.post(this::updateSession); }

    private void updateSession() {
        if (thread == null) return;
        boolean playing = !paused;
        session.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, title.isEmpty() ? "CW News" : title).putString(MediaMetadata.METADATA_KEY_ARTIST, source).build());
        session.setPlaybackState(new PlaybackState.Builder()
            .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_STOP)
            .setState(playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED, PlaybackState.PLAYBACK_POSITION_UNKNOWN, playing ? 1 : 0).build());
        getSystemService(NotificationManager.class).notify(1, notification());
    }

    private int drawable(String n) { return getResources().getIdentifier(n, "drawable", getPackageName()); }
    private Notification.Action action(String icon, String label, String a, int code) {
        PendingIntent p = PendingIntent.getService(this, code, new Intent(this, CwService.class).setAction(a), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Action.Builder(Icon.createWithResource(this, drawable(icon)), label, p).build();
    }
    private Notification notification() {
        boolean playing = thread != null && !paused;
        PendingIntent open = PendingIntent.getActivity(this, 9, new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CH).setSmallIcon(drawable("ic_play"))
            .setContentTitle(title.isEmpty() ? "CW News" : title).setContentText(source.isEmpty() ? (playing ? "Listening for new stories" : "Paused") : source)
            .setContentIntent(open).setVisibility(Notification.VISIBILITY_PUBLIC).setOngoing(playing).setShowWhen(false)
            .addAction(action("ic_prev", "Previous", PREV, 1))
            .addAction(action(playing ? "ic_pause" : "ic_play", playing ? "Pause" : "Play", TOGGLE, 2))
            .addAction(action("ic_next", "Next", NEXT, 3))
            .addAction(action("ic_stop", "Stop", STOP, 4))
            .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0, 1, 2)).build();
    }

    @Override public void onDestroy() {
        alive = false;
        if (running) { running = false; noteStop("Android stopped the playing in the background."); prefs.edit().putBoolean("playing", false).putBoolean("stopKill", true).apply(); }
        storyLoader.shutdown();
        session.release();
        if (noisyOn) { try { unregisterReceiver(noisy); } catch (RuntimeException ignored) { } noisyOn = false; }
        if (wake.isHeld()) wake.release();
        super.onDestroy();
    }
}
