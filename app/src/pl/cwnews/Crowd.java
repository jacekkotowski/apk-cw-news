package pl.cwnews;

import java.util.List;

/**
 * Many stations around one frequency at once: a pile-up calling the user (Pileup), or a rare DX working split with
 * its callers (Dx). The band gives each operator a station of its own, so overs overlap; the crowd decides who sends
 * what and when, on its own clock, and hears when each over has been sent. Pure Java.
 */
interface Crowd extends Live {
    /** An over to start now: operator who sends text at the band's speed times speed. */
    final class Burst {
        final int who; final String text; final double speed;
        Burst(int who, String text, double speed) { this.who = who; this.text = text; this.speed = speed; }
    }

    /** The operators by index. The list grows as stations join; an index never changes. */
    List<Qso.Op> ops();
    /** Where operator who transmits now, in kHz. */
    double khz(int who);
    /** The frequency the crowd is about: the user's for a pile-up, the DX's own for split. */
    double baseKhz();
    /** Time passes on the crowd's clock; returns the overs due to start now. */
    List<Burst> advance(double seconds);
    /** The band has finished sending an over of operator who. */
    void sent(int who);
    /** The user's over, keyed on txKhz; a reply waits afterS seconds more, for the user's own sending to finish. */
    void userOver(Heard h, double afterS, double txKhz);
    /** Whether the crowd has gone (QRT, or the DX's time is up); its stations go once they are quiet. */
    boolean gone();
}
