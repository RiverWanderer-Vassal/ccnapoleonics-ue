# Learning from tournament logs (the AI opponent)

Reads the chat of CCN v4/v5 VASSAL logs from the commandsandcolors.net tournament threads and counts what the players
did, in the same shape as `ccnue.engine.BotStats` counts the bot, so the two can be compared. The logs themselves are
other players' games and are not committed; they are fetched into `ai-logs/` (git-ignored), and the training set keeps
no names (cc-ue-core `docs/ai-opponent.md`, consent).

1. `python3 -I tools/ai/crawl_ccnnet.py` – index the .vlog attachments of every General-forum topic (needs
   www.commandsandcolors.net reachable) into `ai-logs/vlog_index.json`; write the URLs to `ai-logs/urls.txt`.
2. `python3 -I tools/ai/fetch_logs.py` – download them (resumable) and extract each into `ai-logs/ev_all/<sha12>.json`
   with `extract.py` (turns, cards, attacks and targets, rolls, hits, squares, flags; undone lines dropped; scenario code).
3. `python3 -I tools/ai/human_stats.py ai-logs/ev_all [B001,B003,...]` – the human tables (Standard v4/v5 only).
4. `java -cp <classes> ccnue.engine.BotStats 10 B001,B003,R203,A302 --opts DECK:GMT90` – the bot's tables.

First comparison (6 Nov 2026, 467 logs; the four scenarios both the tournaments and the engine have, 81 human games):
humans finish in a median 14 turns a side, the bot 27; the card mix is close; the bot never played Leader Bonus Orders
or Battle Back Bonus and seldom Call Forward Reserves, and squared every 2+ block unit against cavalry (players square
1-block units 75%, 3-4 block units about half). Fixed in HeuristicBot; strength against v1 unchanged (50% of 240).
