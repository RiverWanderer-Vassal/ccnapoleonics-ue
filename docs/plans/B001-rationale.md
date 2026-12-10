# B001 Roliça (French First Position): rationale for the two plans

## How the evidence was read (and where it is thin)
- The 16 logs carry no winner. I matched them to the 18 summaries by turn count. Eight match uniquely: British wins G4, G5, G10, G13, G16; French wins G2, G8; G6 unclear. Four more are French wins or French leads either way round (G1/G15, G11/G12). G3/G14 and G7/G9 cannot be told apart and are left out of the winner/loser counts. So the groups are 5 British wins against 6 French wins or leads: small.
- The summaries' "battles by section" disagree with the cards. They put most British battles on LEFT and French winners' battles on RIGHT (17 of 20), while the same games' section cards are mostly Right/Centre (British) and Left/Centre (French). The sections may be mirrored in the summariser, or my matching may be wrong. I trusted the direct evidence: cards and squares.
- Squares: 13 Portuguese, 2 British, 5 French. The west (the Portuguese wing against the French left) is where the French cavalry does its work.
- Objective hills: a banner was added by hand in 4 games (G6, G9, G10, G16) and the claim tip shown in 6. Which hill is not recorded.

## British (TOP)
- **Do not open on every front.** Section cards on British turns 1–5: winners Centre 8, Right 6, Left 1; losers Right 9, Left 8, Centre 7. Winners shot and staged in the centre first. Hence Opening: CENTER advance, LEFT advance (half weight; the wing has six rows to cover).
- **Strike left in the middle game.** Turns 6–12: winners Left 10, Centre 5, Right 3; losers Centre 6, Left 4, Right 4. The British wing (2 Line, Heavy Cavalry, Horse Artillery, Fergusson) faces empty ground and the east end of the ridge. Hence Strike: LEFT attack, objective 12,9. The centre is unnamed there: losers kept playing Centre cards into the ridge (11 after turn 5 against the winners' 6), and the bot's own staging is safer than a push uphill.
- **Keep the Portuguese out of the cavalry's reach** (RIGHT hold): 13 Portuguese squares, and French wins come from infantry kills (British lost 3–5 infantry in every French win, 1–2 in most British wins).
- **Finish:** winners' late cards were Right 6 and Bayonet Charge 5, so everything goes forward and (3,9) is added. The trigger (3 banners or turn 13) is a judgement; median game length is about 15 turns a side.
- **Switches:** behind by 2, the Portuguese are refused; at 4 banners, attack. G16 (the quickest British win, 16 turns) took an objective banner on turn 7 after La Grande Manoeuvre and cavalry cards: one game, but it supports going for the hill early.
- Thin: which hill; whether "advance" pulls the centre too close in the opening.

## French (BOTTOM)
- **Outnumbered 9 units to 14, 5 cards to 6:** hold the ridge (CENTER hold) and kill what comes within reach. French wins show 3–5 British infantry lost; British wins show 3–5 French infantry lost, so leaving the ridge early is what loses.
- **Be active early on the left and centre, not the right.** Turns 1–5, French winners: Centre 9, Left 7, Right 2, with Coordinated Advance 3, Force March 2, Bayonet Charge 2; in British wins the French spread 3/3/3. The quick French wins (G2, 15 turns; G8, 17) played section cards every turn from turn 1. Hence LEFT advance, then LEFT attack against the Portuguese (the squares).
- **RIGHT hold with objective 12,9** from the Fight phase: the right is empty at the start and the British wing arrives there in the middle game. The Guard phase (British at 3 banners, or turn 12) names both hills, since a hill banner then decides the game.
- **Switches:** at 3 banners CENTER advance, at 4 attack (French wins ran away: 5–0 twice, 5–1, 5–2); behind by 2, counter-attack from the ridge, since holding no longer wins. The last is from general guidance ("passive play often loses on banners", ai-tactics.md), not from these logs.
- Thin: "hold" may pull ridge units back to the reverse slope under artillery fire; that is sound by the guidance but untested here. The right-flank guard rests on terrain, not on logs.

## French v2 (after the first test: plan 18 of 40 against a French baseline of 0.532)
The battle-by-section counts in the summaries are now known to be wrong (Attacker marker taken in hash order), so v1's reading from cards and squares stands. What changed, and why:
- **All "hold" postures removed** (CENTER and RIGHT in every phase, LEFT in Guard). Hold penalises any unit the enemy can reach. On the ridge, every firing hex is within reach of 14 British units and two batteries, so hold paid the bot to leave the hills or not to step up and fire. The French winners' early Centre cards (9 on turns 1–5) show the ridge fighting, not sheltering. v1's Guard phase held all three sections from turn 12, which made the whole army timid in the endgame. The centre is now unnamed: the bot's own score already values cover.
- **LEFT attack softened to advance.** Attack (0.6 of a block per adjacent unit) pulled the Light Infantry off the ridge end (4,6) and the Light Cavalry into Portuguese standing in wood (4,3) and on a hill (2,3), where a square leaves cavalry with 0 dice. The winners' Left cards (7 early) are kept as a lean, with the timing left to the bot.
- **Switches "behind by 2: CENTER attack" and "3 banners: CENTER advance" dropped.** Both sent the smaller army downhill; neither had support in the logs. Only "4 banners: attack" stays.
- **Objective 12,9 from turn 1** (v1: from the Fight phase), with no RIGHT posture. The British plan now turns the east end for that hill; v1's RIGHT hold penalised any unit sent to block it. The objective term alone draws a unit towards the town (10,7) and the hill, and is the only standing instruction on that flank. Both hills are named from British 3 banners or turn 12.
- Thin: untested. The objective may tie down one unit of nine against a British player who does not go for the hill; if v2 does no better against the plain Stronger, test it without the opening objective.
