package pl.cwnews;

/**
 * Whatever the user is in a contact with: one partner (Partner) or the QRS net (Net). The band asks it for the next
 * over after each of the user's overs and after silence; the page shows its hint and suggested text. Pure Java.
 */
interface Live {
    /** The call of the station the user works (the net control for a net). */
    String call();
    /** Partner.CALL to Partner.DONE. */
    int stage();
    boolean done();
    /** The reply to the user's over, or null when there is none. */
    Qso.Tx hear(Heard h, double seconds, double offsetHz, double userWpm);
    /** Called with the seconds of quiet; the next over, or null to keep waiting. */
    Qso.Tx silence(double seconds);
    /** A ready text to send now, or "". */
    String suggest();
    /** What would be natural to send now, in plain words. */
    String hint();
    /** What the user's over is read against. */
    Heard.Expect expect();
    /** The contact for the log. */
    Partner.Contact result();
}
