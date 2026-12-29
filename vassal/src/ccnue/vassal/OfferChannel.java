package ccnue.vassal;

import ccnue.engine.Scenario;

/** A place a battle can be offered to an opponent, or joined from (Mark, 28 Dec 2026: "Build Offer and Join … for v4
 *  generally"; one shape agreed with the Yukibot thread, so that an offer can go out on every channel at once and the
 *  first opponent to arrive takes it). v4 rooms on the Vassal server are one channel ({@link V4Channel}); the dev
 *  copy's Yuki site is another. Possibly core: nothing in it is CCN's own but the Scenario type.
 *
 *  The Offer screen ({@code OfferWindow}) calls {@link #offer} on every ticked channel whose {@link #canPlay} is true,
 *  and on the first {@link Listener#seated} it calls {@link #withdraw} on all the others. */
public interface OfferChannel extends ccue.vassal.OfferChannel<Scenario> {
  // core ccue.vassal.OfferChannel (v0.145.0) holds the shape: Invitation, Listener, id, name, canPlay, offer, join,
  // withdraw, chosen, lost
}
