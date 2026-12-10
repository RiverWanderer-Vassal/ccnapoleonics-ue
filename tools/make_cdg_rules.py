#!/usr/bin/env python3
"""Help > Rules > Solo Rules (CDG) (Mark, 29 Nov 2026: "include a link to the solo rules and relevant player sheet
(combined)"): GMT's CDG Solo System Rules Summary joined with this game's playsheet, one PDF per format. The pages are
copied as they are (pdfunite: no recompression). GMT material: art/ is git-ignored, and tools/package.sh leaves the
PDFs out of the public builds (Guest and Public).

Sources (iCloud CCUE/videos/art/cdg-solo-pack2, also /mnt/project-files/ccn-howto/cdg-solo-pack2):
  CDG_Solo_Pack2_Final_Rules.pdf (Pack 2's Rules Summary, GMT's
  https://gmtwebsiteassets.s3.us-west-2.amazonaws.com/CDG_Solo_Pack2/CDG_Solo_Pack2_Final_Rules.pdf),
  CDG_Solo_CCN_playsheet.pdf and CDG_Solo_CCN_Epic_playsheet.pdf (pages 9-10 and 11-12 of GMT's
  https://gmtwebsiteassets.s3.us-west-2.amazonaws.com/CDG_Solo_Pack2/CDG_Solo_System_Pack2_Playsheets.pdf)

Usage: make_cdg_rules.py <cdg-solo-pack2 folder> <art dir>   (needs pdfunite, from poppler-utils)
Writes <art>/cdg_rules_ccn.pdf (standard battles) and <art>/cdg_rules_ccn_epic.pdf (EPIC and Grand Battles).
"""
import os, subprocess, sys

src, art = sys.argv[1], sys.argv[2]
rules = os.path.join(src, 'CDG_Solo_Pack2_Final_Rules.pdf')
for out, sheet in (('cdg_rules_ccn.pdf', 'CDG_Solo_CCN_playsheet.pdf'), ('cdg_rules_ccn_epic.pdf', 'CDG_Solo_CCN_Epic_playsheet.pdf')):
    subprocess.run(['pdfunite', rules, os.path.join(src, sheet), os.path.join(art, out)], check=True)
    print(out, os.path.getsize(os.path.join(art, out)))
